package com.bupt.ticket.terminal.service;

import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.exception.TicketSystemException;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.terminal.socket.TerminalServiceSocketAdapter;
import com.bupt.ticket.terminal.config.TerminalConfig;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

/**
 * 终端服务实现类
 */
public class TerminalServiceImpl implements TerminalService {

    private final TerminalServiceSocketAdapter socketAdapter;
    private final Map<String, Train> trainCache;
    private TerminalStatus terminalStatus;

    private Thread heartbeatThread;
    private boolean terminalRegistered = false;
    private volatile boolean running = false;

    public TerminalServiceImpl() {
        String host = NetworkConfig.getCoreServerHost();
        int port = NetworkConfig.getCoreServerPort();
        boolean useMockMode = useMockMode();

        // 1. 创建 Adapter
        this.socketAdapter = new TerminalServiceSocketAdapter();

        // 🔧 架构师修改：在此处注入终端元数据！
        // 这样在 initializeConnection() -> connect() -> sendRegisterHandshake() 时，Adapter 就知道发什么了
        this.socketAdapter.setTerminalInfo(
                TerminalConfig.getDynamicTerminalId(),
                TerminalConfig.TERMINAL_TYPE.name()
        );

        this.trainCache = new HashMap<>();
        initializeTerminalStatus();

        // 2. 初始化连接 (内部会调用 connect -> sendRegisterHandshake)
        initializeConnection();
    }

    private boolean useMockMode() {
        try {
            Class<?> networkConfigClass = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = networkConfigClass.getMethod("useMock");
            return (Boolean) method.invoke(null);
        } catch (Exception e) {
            System.err.println("⚠️ 获取运行模式失败，使用默认Mock模式: " + e.getMessage());
            return true;
        }
    }

    // 🔧 新增：复制TerminalConfig中的配置方法到TerminalServiceImpl
    private String getCoreServerHost() {
        try {
            // 直接从NetworkConfig获取，避免循环依赖
            Class<?> networkConfigClass = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = networkConfigClass.getMethod("getCoreServerHost");
            return (String) method.invoke(null);
        } catch (Exception e) {
            return "localhost"; // 默认值
        }
    }

    private int getCoreServerPort() {
        try {
            Class<?> networkConfigClass = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = networkConfigClass.getMethod("getCoreServerPort");
            return (Integer) method.invoke(null);
        } catch (Exception e) {
            return 8888; // 默认值
        }
    }

    private void initializeConnection() {
        try {
            System.out.println("🔗 初始化终端连接...");

            // 如果是真实模式，建立连接并注册
            if (!TerminalConfig.useMockMode()) {
                if (registerTerminal()) {
                    terminalRegistered = true;
                    startHeartbeatThread();
                    System.out.println("✅ 终端连接初始化完成");
                } else {
                    System.err.println("❌ 终端注册失败");
                }
            } else {
                System.out.println("🎭 Mock模式，跳过真实连接");
            }
        } catch (Exception e) {
            System.err.println("❌ 连接初始化失败: " + e.getMessage());
        }
    }

    private void startHeartbeatThread() {
        running = true;
        heartbeatThread = new Thread(() -> {
            System.out.println("💓 心跳线程启动");
            while (running) {
                try {
                    Thread.sleep(25000); // 25秒一次心跳
                    if (terminalRegistered) {
                        boolean success = sendHeartbeat();
                        if (!success) {
                            System.err.println("💓 心跳失败，尝试重新连接...");
                            // 心跳失败时尝试重新连接
                            if (reconnect()) {
                                System.out.println("✅ 重新连接成功");
                            }
                        }
                    }
                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    System.err.println("💓 心跳线程异常: " + e.getMessage());
                }
            }
            System.out.println("💓 心跳线程停止");
        });
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    /**
     * 重新连接
     */
    private boolean reconnect() {
        try {
            terminalRegistered = false;
            if (socketAdapter.reconnect()) {
                return registerTerminal();
            }
        } catch (Exception e) {
            System.err.println("❌ 重新连接失败: " + e.getMessage());
        }
        return false;
    }

    private void initializeTerminalStatus() {
        this.terminalStatus = new TerminalStatus();
        this.terminalStatus.setTerminalId(TerminalConfig.TERMINAL_ID);
        this.terminalStatus.setTerminalType(TerminalConfig.TERMINAL_TYPE.name());
        this.terminalStatus.setOnline(false);
        this.terminalStatus.setStartTime(java.time.LocalDateTime.now());
    }

    @Override
    public boolean registerTerminal() {

        if (terminalRegistered) {
            System.out.println("⚠️ 终端已注册，跳过重复注册");
            return true;
        }

        try {
            SocketMessage request = new SocketMessage(
                    MessageType.TERMINAL_REGISTER,
                    terminalStatus,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);
            if (!response.isError()) {
                terminalStatus.setOnline(true);
                terminalStatus.updateHeartbeat();
                System.out.println("✅ 终端注册成功");
                return true;
            }
        } catch (Exception e) {
            System.out.println("❌ 终端注册失败: " + e.getMessage());
        }
        return false;
    }

    // 🔧 添加关闭方法
    public void shutdown() {
        running = false;
        terminalRegistered = false;

        // 停止心跳线程
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
        }

        // 注销终端
        try {
            unregisterTerminal();
        } catch (Exception e) {
            System.err.println("关闭时注销失败: " + e.getMessage());
        }

        // 断开连接
        socketAdapter.disconnect();
        System.out.println("🔌 终端服务已关闭");
    }

    @Override
    public List<Train> refreshTrainList() {
        try {
            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_TRAIN_LIST,
                    null,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);

            if (response.isError()) {
                throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "获取车次列表失败");
            }

            List<Train> trains = JsonUtils.safeFromJsonArray(
                    JsonUtils.toJson(response.getData()),
                    Train.class
            );

            // 更新缓存
            updateTrainCache(trains);

            System.out.println("✅ 刷新车次列表成功，数量: " + trains.size());
            return trains;

        } catch (Exception e) {
            System.out.println("❌ 刷新车次列表失败: " + e.getMessage());
            throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "获取车次信息失败，请检查网络连接", e);
        }
    }

    @Override
    public LockResult lockTickets(PurchaseRequest request) {
        // 参数验证
        if (!request.isValid()) {
            String errorMsg = request.getValidationError();
            System.out.println("❌ 购票参数验证失败: " + errorMsg);
            return LockResult.failure(errorMsg, ErrorCode.INVALID_PASSENGER_COUNT.name());
        }

        request.setTerminalId(TerminalConfig.getDynamicTerminalId());

        try {
            SocketMessage message = new SocketMessage(
                    MessageType.LOCK_TICKET_REQUEST,
                    request,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(message);

            // 🔧 修复：使用安全反序列化方法
            LockResult result = JsonUtils.safeFromJson(
                    JsonUtils.toJson(response.getData()),
                    LockResult.class
            );

            // 🔍 添加调试信息
            System.out.println("🔍 锁票响应详情:");
            System.out.println("  - 响应类型: " + response.getType());
            System.out.println("  - 响应数据类: " + (response.getData() != null ? response.getData().getClass().getName() : "null"));
            System.out.println("  - 反序列化结果: " + (result != null ? result.isSuccess() : "null"));
            if (result != null) {
                System.out.println("  - 订单号: " + result.getOrderId());
                System.out.println("  - 消息: " + result.getMessage());
            }

            if (result != null && result.isSuccess()) {
                System.out.println("✅ 锁票成功 - 车次:" + request.getTrainId() + ", 订单:" + result.getOrderId());
            } else {
                String failureMsg = result != null ? result.getMessage() : "锁票响应为空";
                System.out.println("❌ 锁票失败 - 车次:" + request.getTrainId() + ", 原因:" + failureMsg);
            }

            return result != null ? result : LockResult.failure("锁票响应解析失败", ErrorCode.SYSTEM_ERROR.name());

        } catch (Exception e) {
            System.out.println("❌ 锁票请求失败: " + e.getMessage());
            e.printStackTrace(); // 🔧 添加堆栈跟踪以便调试
            return LockResult.failure("锁票请求失败: " + e.getMessage(), ErrorCode.NETWORK_ERROR.name());
        }
    }

    @Override
    public boolean confirmPurchase(String orderId) {
        try {
            System.out.println("💰 开始处理支付确认，订单号: " + orderId);

            // 首先查询当前订单状态
            Order currentOrder = queryOrderStatus(orderId);
            if (currentOrder == null) {
                System.out.println("❌ 支付确认失败 - 订单不存在: " + orderId);
                return false;
            }

            System.out.println("🔍 支付前订单状态: " + currentOrder.getStatusDescription());

            // 检查订单状态是否允许支付
            if (currentOrder.getStatus() != OrderStatus.PENDING_PAYMENT) {
                System.out.println("❌ 支付确认失败 - 订单状态不允许支付: " + currentOrder.getStatusDescription());
                return false;
            }

            // 检查是否已超时
            if (currentOrder.isLockExpired()) {
                System.out.println("❌ 支付确认失败 - 订单已超时");
                return false;
            }

            Map<String, String> paymentData = new HashMap<>();
            paymentData.put("orderId", orderId);
            paymentData.put("paymentTime", java.time.LocalDateTime.now().toString());
            paymentData.put("terminalId", TerminalConfig.TERMINAL_ID);
            paymentData.put("paymentMethod", "在线支付");

            SocketMessage message = new SocketMessage(
                    MessageType.CONFIRM_PURCHASE,
                    paymentData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            System.out.println("📤 发送支付确认请求...");
            SocketMessage response = socketAdapter.sendRequest(message);

            // 详细的响应检查
            if (response == null) {
                System.out.println("❌ 支付确认响应为null");
                return false;
            }

            if (response.isError()) {
                System.out.println("❌ 支付确认响应包含错误: " + response.getData());
                return false;
            }

            Object responseData = response.getData();
            System.out.println("📥 支付确认响应数据: " + responseData);
            System.out.println("📥 支付确认响应数据类型: " + (responseData != null ? responseData.getClass().getName() : "null"));

            boolean success;
            if (responseData instanceof Boolean) {
                success = (Boolean) responseData;
            } else if (responseData instanceof String) {
                success = Boolean.parseBoolean((String) responseData);
            } else {
                System.out.println("❌ 支付确认响应数据类型不支持: " + responseData);
                success = false;
            }

            if (success) {
                System.out.println("✅ 确认购票成功 - 订单:" + orderId);

                // 支付成功后立即查询订单状态确认
                try {
                    Thread.sleep(500); // 等待一下让服务端处理完成
                    Order updatedOrder = queryOrderStatus(orderId);
                    if (updatedOrder != null) {
                        System.out.println("🔍 支付后订单状态确认: " + updatedOrder.getStatusDescription());
                        if (updatedOrder.getStatus() == OrderStatus.PAID) {
                            System.out.println("🎉 购票流程完成! 订单状态已更新为已支付");
                        } else {
                            System.out.println("⚠️ 支付后订单状态未正确更新，当前状态: " + updatedOrder.getStatusDescription());
                        }
                    } else {
                        System.out.println("⚠️ 支付后订单查询返回null");
                    }
                } catch (Exception e) {
                    System.out.println("⚠️ 支付后状态查询失败: " + e.getMessage());
                }
            } else {
                System.out.println("❌ 确认购票失败 - 订单:" + orderId);
            }

            return success;

        } catch (Exception e) {
            System.out.println("❌ 确认购票请求失败: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    @Override
    public boolean cancelOrder(String orderId) {
        try {
            Map<String, String> cancelData = new HashMap<>();
            cancelData.put("orderId", orderId);

            SocketMessage message = new SocketMessage(
                    MessageType.CANCEL_ORDER,
                    cancelData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(message);
            boolean success = (Boolean) response.getData();

            if (success) {
                System.out.println("✅ 取消订单成功 - 订单:" + orderId);
            } else {
                System.out.println("❌ 取消订单失败 - 订单:" + orderId);
            }

            return success;
        } catch (Exception e) {
            System.out.println("❌ 取消订单请求失败: " + e.getMessage());
            return false;
        }
    }

    @Override
    public Order queryOrderStatus(String orderId) {
        try {
            System.out.println("🔍 查询订单状态，订单号: " + orderId);

            Map<String, String> query = new HashMap<>();
            query.put("orderId", orderId);
            query.put("terminalId", TerminalConfig.TERMINAL_ID);

            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_ORDER_STATUS,
                    query,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);

            if (response == null) {
                System.out.println("❌ 订单状态查询响应为null");
                return null;
            }

            if (response.isError()) {
                System.out.println("❌ 订单状态查询响应包含错误: " + response.getData());
                return null;
            }

            Order order = JsonUtils.safeFromJson(
                    JsonUtils.toJson(response.getData()),
                    Order.class
            );

            if (order != null) {
                System.out.println("✅ 订单状态查询成功 - 订单:" + orderId + " 状态:" + order.getStatusDescription());
            } else {
                System.out.println("⚠️ 订单状态查询返回null");
            }

            return order;
        } catch (Exception e) {
            System.out.println("❌ 查询订单状态失败: " + e.getMessage());
            e.printStackTrace();
            throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "查询订单状态失败", e);
        }
    }

    @Override
    public boolean sendHeartbeat() {
        try {
            SocketMessage request = new SocketMessage(
                    MessageType.HEARTBEAT,
                    null,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            socketAdapter.sendRequest(request);
            terminalStatus.updateHeartbeat();
            return true;
        } catch (Exception e) {
            terminalStatus.setOnline(false);
            System.out.println("⚠️ 心跳发送失败: " + e.getMessage());
            return false;
        }
    }

    @Override
    public Train queryTrainDetail(String trainId) {
        return trainCache.get(trainId);
    }

    @Override
    public TerminalStatus getTerminalStatus() {
        return terminalStatus;
    }

    @Override
    public boolean checkSystemHealth() {
        return terminalStatus.isOnline() && !terminalStatus.isHeartbeatTimeout();
    }

    @Override
    public boolean unregisterTerminal() {
        try {
            SocketMessage request = new SocketMessage(
                    MessageType.TERMINAL_UNREGISTER,
                    null,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);
            if (!response.isError()) {
                terminalStatus.setOnline(false);
                System.out.println("✅ 终端注销成功");
                return true;
            }
        } catch (Exception e) {
            System.out.println("❌ 终端注销失败: " + e.getMessage());
        }
        return false;
    }

    // ==================== 新增退票相关方法实现 ====================

    @Override
    public RefundResult applyRefund(String orderId, String refundReason) {
        try {
            Map<String, String> refundData = new HashMap<>();
            refundData.put("orderId", orderId);
            refundData.put("refundReason", refundReason);
            refundData.put("refundTime", java.time.LocalDateTime.now().toString());

            SocketMessage request = new SocketMessage(
                    MessageType.REFUND_REQUEST,
                    refundData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);
            RefundResult result = JsonUtils.safeFromJson(
                    JsonUtils.toJson(response.getData()),
                    RefundResult.class
            );

            if (result.isSuccess()) {
                System.out.println("✅ 退票申请成功 - 订单:" + orderId + ", 退款单号:" + result.getRefundId());
            } else {
                System.out.println("❌ 退票申请失败 - 订单:" + orderId + ", 原因:" + result.getMessage());
            }

            return result;

        } catch (Exception e) {
            System.out.println("❌ 退票申请请求失败: " + e.getMessage());
            return new RefundResult(false, "退票申请失败: " + e.getMessage());
        }
    }

    @Override
    public RefundPolicy queryRefundPolicy(String orderId) {
        try {
            Map<String, String> queryData = new HashMap<>();
            queryData.put("orderId", orderId);

            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_REFUND_POLICY,
                    queryData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);
            RefundPolicy policy = JsonUtils.safeFromJson(
                    JsonUtils.toJson(response.getData()),
                    RefundPolicy.class
            );

            System.out.println("✅ 查询退票策略成功 - 订单:" + orderId);
            return policy;

        } catch (Exception e) {
            System.out.println("❌ 查询退票策略失败: " + e.getMessage());
            // 返回默认退票策略
            return new RefundPolicy(true, "发车前2小时", 0.2, "默认退票规则");
        }
    }

    @Override
    public List<Order> getRefundableOrders() {
        try {
            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_REFUNDABLE_ORDERS,
                    null,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);

            List<Order> refundableOrders = JsonUtils.safeFromJsonArray(
                    JsonUtils.toJson(response.getData()),
                    Order.class
            );

            System.out.println("✅ 查询可退票订单成功，数量: " + refundableOrders.size());
            return refundableOrders;

        } catch (Exception e) {
            System.out.println("❌ 查询可退票订单失败: " + e.getMessage());
            throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "查询可退票订单失败", e);
        }
    }

    @Override
    public boolean cancelRefund(String refundId) {
        try {
            Map<String, String> cancelData = new HashMap<>();
            cancelData.put("refundId", refundId);

            SocketMessage request = new SocketMessage(
                    MessageType.CANCEL_REFUND,
                    cancelData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);
            boolean success = (Boolean) response.getData();

            if (success) {
                System.out.println("✅ 取消退票申请成功 - 退款单号:" + refundId);
            } else {
                System.out.println("❌ 取消退票申请失败 - 退款单号:" + refundId);
            }

            return success;

        } catch (Exception e) {
            System.out.println("❌ 取消退票申请请求失败: " + e.getMessage());
            return false;
        }
    }

    private void updateTrainCache(List<Train> trains) {
        trainCache.clear();
        for (Train train : trains) {
            trainCache.put(train.getTrainId(), train);
        }
    }

    // 在 TerminalServiceImpl.java 中添加按日期查询的方法
    @Override
    public List<Train> queryTrainsByDate(String travelDate) {
        try {
            Map<String, String> queryData = new HashMap<>();
            queryData.put("travelDate", travelDate);
            queryData.put("terminalId", TerminalConfig.TERMINAL_ID);

            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_TRAINS_BY_DATE,
                    queryData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);

            if (response.isError()) {
                throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "按日期查询车次失败");
            }

            // 🔧 修复：使用安全反序列化方法
            List<Train> trains = JsonUtils.safeFromJsonArray(
                    JsonUtils.toJson(response.getData()),
                    Train.class
            );

            // 更新缓存
            updateTrainCache(trains);

            System.out.println("✅ 按日期查询车次成功 - 日期:" + travelDate + " 数量:" + trains.size());
            return trains;

        } catch (Exception e) {
            System.out.println("❌ 按日期查询车次失败: " + e.getMessage());
            throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "查询车次信息失败，请检查网络连接", e);
        }
    }


    @Override
    public List<Order> getAllOrdersByTerminal(String terminalId) throws Exception {
        try {
            Map<String, String> queryData = new HashMap<>();
            queryData.put("terminalId", terminalId);

            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_ORDERS_BY_TERMINAL,
                    queryData,
                    TerminalConfig.TERMINAL_ID,
                    "ticket-core"
            );

            SocketMessage response = socketAdapter.sendRequest(request);

            if (response.isError()) {
                throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "查询订单列表失败: " + response.getData());
            }

            List<Order> orders = JsonUtils.safeFromJsonArray(
                    JsonUtils.toJson(response.getData()),
                    Order.class
            );

            System.out.println("✅ 查询终端订单列表成功 - 终端:" + terminalId + " 数量:" + orders.size());
            return orders;

        } catch (Exception e) {
            System.out.println("❌ 查询终端订单列表失败: " + e.getMessage());
            throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "查询订单列表失败，请检查网络连接", e);
        }
    }
}