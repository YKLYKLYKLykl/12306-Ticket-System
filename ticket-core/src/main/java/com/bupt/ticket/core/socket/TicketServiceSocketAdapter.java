package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.core.manager.OrderManager;
import com.bupt.ticket.core.manager.TicketManager;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 票务服务Socket适配器
 * 负责将Socket消息路由到对应的业务服务
 * 提供Mock实现支持独立开发
 * - 消息类型到业务处理器的路由映射
 * - 提供Mock业务逻辑支持独立开发
 * - 统一错误处理和响应格式
 */
public class TicketServiceSocketAdapter {

    // 业务服务引用（后期替换为真实实现）
    private Object ticketService; // 临时使用Object，后期替换为TicketService
    private Object orderService;  // 临时使用Object，后期替换为OrderService

    // Mock数据存储
    private final Map<String, Train> mockTrains = new ConcurrentHashMap<>();
    private final Map<String, SocketMessage> mockResponses = new ConcurrentHashMap<>();

    // 消息处理器注册表
    private final Map<MessageType, MessageHandler> messageHandlers = new HashMap<>();

    // 长连接相关变量
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private boolean connected = false;

    // 添加host和port变量
    private String host;
    private int port;

    private final TicketManager ticketManager;

    /**
     * 构造函数 - 初始化消息处理器
     */
    public TicketServiceSocketAdapter() {
        this.ticketManager = TicketManager.getInstance();

        initializeMessageHandlers();

        // 🔧 修复：只在Mock模式下初始化Mock数据
        if (isMockMode()) {
            initializeMockData();
        } else {
            System.out.println("🔧 真实模式，跳过Mock数据初始化");
        }
    }

    /**
     * 检查是否处于Mock模式
     */
    private boolean isMockMode() {
        try {
            Class<?> networkConfigClass = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = networkConfigClass.getMethod("useMock");
            return (Boolean) method.invoke(null);
        } catch (Exception e) {
            System.err.println("⚠️ 获取运行模式失败，默认使用Mock模式: " + e.getMessage());
            return true;
        }
    }

    /**
     * 初始化消息处理器映射
     */
    private void initializeMessageHandlers() {
        // 票源系统消息处理
        messageHandlers.put(MessageType.SYNC_TRAIN_INFO, this::handleSyncTrainInfo);
        messageHandlers.put(MessageType.ADD_NEW_TRAIN, this::handleAddNewTrain);
        messageHandlers.put(MessageType.QUERY_TRAIN_INVENTORY, this::handleQueryTrainInventory);
        messageHandlers.put(MessageType.SOURCE_REGISTER, this::handleSourceRegister);

        // 购票终端消息处理
        messageHandlers.put(MessageType.QUERY_TRAIN_LIST, this::handleQueryTrainList);
        messageHandlers.put(MessageType.LOCK_TICKET_REQUEST, this::handleLockTicketRequest);
        messageHandlers.put(MessageType.CONFIRM_PURCHASE, this::handleConfirmPurchase);
        messageHandlers.put(MessageType.CANCEL_ORDER, this::handleCancelOrder);
        messageHandlers.put(MessageType.QUERY_ORDER_STATUS, this::handleQueryOrderStatus);
        messageHandlers.put(MessageType.REFRESH_TICKET_INFO, this::handleRefreshTicketInfo);

        // 系统管理消息处理
        messageHandlers.put(MessageType.HEARTBEAT, this::handleHeartbeat);
        messageHandlers.put(MessageType.TERMINAL_REGISTER, this::handleTerminalRegister);

        // 添加缺失的消息类型
        messageHandlers.put(MessageType.QUERY_TRAINS_BY_DATE, this::handleQueryTrainsByDate);
        messageHandlers.put(MessageType.QUERY_ORDERS_BY_TERMINAL, this::handleQueryOrdersByTerminal);
    }

    /**
     * 初始化Mock测试数据
     */
    private void initializeMockData() {
        // 创建模拟车次数据
        Train train1 = new Train();
        train1.setTrainId("G101");
        train1.setTrainName("京沪高铁");
        train1.setFromStation("北京南");
        train1.setToStation("上海虹桥");
        train1.setDepartureTime("08:00");
        train1.setArrivalTime("13:00");

        Map<String, Integer> inventory1 = new HashMap<>();
        inventory1.put("二等座", 150);
        inventory1.put("一等座", 80);
        inventory1.put("商务座", 20);
        train1.setSeatInventory(inventory1);

        mockTrains.put("G101", train1);

        Train train2 = new Train();
        train2.setTrainId("G202");
        train2.setTrainName("京广高铁");
        train2.setFromStation("北京西");
        train2.setToStation("广州南");
        train2.setDepartureTime("09:30");
        train2.setArrivalTime("17:30");

        Map<String, Integer> inventory2 = new HashMap<>();
        inventory2.put("二等座", 120);
        inventory2.put("一等座", 60);
        inventory2.put("商务座", 15);
        train2.setSeatInventory(inventory2);

        mockTrains.put("G202", train2);

        System.out.println("🎭 Mock数据初始化完成，车次数量: " + mockTrains.size());
    }

    /**
     * 主消息处理方法
     */
    public SocketMessage handleMessage(SocketMessage request) {
        if (request == null) {
            return createErrorResponse("请求消息为空", ErrorCode.SYSTEM_ERROR);
        }

        try {
            // 根据消息类型获取对应的处理器
            MessageType messageType = request.getType();
            MessageHandler handler = messageHandlers.get(messageType);

            if (handler != null) {
                return handler.handle(request);   // 执行业务处理
            } else {
                return createErrorResponse(
                        "不支持的消息类型: " + messageType,
                        ErrorCode.SYSTEM_ERROR
                );
            }

        } catch (Exception e) {
            System.err.println("❌ 消息处理异常: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse(
                    "消息处理失败: " + e.getMessage(),
                    ErrorCode.SYSTEM_ERROR
            );
        }
    }

    // ==================== 消息处理器实现 ====================

    // 添加票源注册处理器方法
    private SocketMessage handleSourceRegister(SocketMessage request) {
        try {
            String sourceId = request.getSource();

            System.out.println("✅ 处理票源系统注册: " + sourceId);

            // 注册成功响应
            Map<String, Object> responseData = new HashMap<>();
            responseData.put("status", "success");
            responseData.put("message", "票源系统注册成功");
            responseData.put("timestamp", System.currentTimeMillis());

            // 🔧 重要：明确设置响应类型和方向
            SocketMessage response = new SocketMessage(
                    MessageType.SOURCE_REGISTER,
                    responseData,
                    "ticket-core",  // 明确指定源
                    "source-system" // 明确指定目标
            );
            response.setRequestId(request.getRequestId()); // 保持请求ID一致

            System.out.println("✅ 发送票源注册响应: " + response.getType() +
                    " [源: " + response.getSource() + " -> 目标: " + response.getDestination() + "]");


            return response;

        } catch (Exception e) {
            System.err.println("❌ 票源系统注册处理失败: " + e.getMessage());
            return createErrorResponse("票源系统注册失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理车次信息同步（票源系统 → 核心）
     */
    private SocketMessage handleSyncTrainInfo(SocketMessage request) {
        System.out.println("🔄 处理车次信息同步请求");

        try {
            Object data = request.getData();
            Train train = null;

            if (data instanceof Train) {
                train = (Train) data;
            } else if (data instanceof Map) {
                String trainJson = JsonUtils.toJson(data);
                train = JsonUtils.fromJson(trainJson, Train.class);
            } else if (data instanceof String) {
                train = JsonUtils.fromJson((String) data, Train.class);
            }

            if (train != null && train.getTrainId() != null) {
                // 🔧 修复关键：同步到TicketManager
                ticketManager.addOrUpdateTrain(train);

                // 同时更新mock数据（保持兼容性）
                mockTrains.put(train.getTrainId(), train);

                System.out.println("✅ 同步车次信息到TicketManager: " + train.getTrainId());
                System.out.println("📊 车次详情: " + train.getTrainName() +
                        " [" + train.getFromStation() + " → " + train.getToStation() + "]");
                System.out.println("🎫 座位库存: " + train.getSeatInventory());

                return request.createResponse("车次信息同步成功");
            } else {
                return createErrorResponse("无效的车次信息", ErrorCode.INVALID_TRAIN_ID);
            }
        } catch (Exception e) {
            System.err.println("❌ 车次信息同步失败: " + e.getMessage());
            return createErrorResponse("车次信息同步失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理新增车次（票源系统 → 核心）
     */
    private SocketMessage handleAddNewTrain(SocketMessage request) {
        System.out.println("🆕 处理新增车次请求");

        try {
            Train train = JsonUtils.fromJson(JsonUtils.toJson(request.getData()), Train.class);
            if (train != null && train.getTrainId() != null) {
                if (mockTrains.containsKey(train.getTrainId())) {
                    return createErrorResponse("车次已存在", ErrorCode.SYSTEM_ERROR);
                }

                mockTrains.put(train.getTrainId(), train);
                System.out.println("✅ 新增车次: " + train.getTrainId());

                return request.createResponse("车次新增成功");
            } else {
                return createErrorResponse("无效的车次信息", ErrorCode.INVALID_TRAIN_ID);
            }
        } catch (Exception e) {
            return createErrorResponse("车次信息解析失败", ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理车次库存查询（票源系统 → 核心）
     */
    private SocketMessage handleQueryTrainInventory(SocketMessage request) {
        String trainId = (String) request.getData();
        System.out.println("📊 处理车次库存查询: " + trainId);

        Train train = mockTrains.get(trainId);
        if (train != null) {
            return request.createResponse(train.getSeatInventory());
        } else {
            return createErrorResponse("车次不存在: " + trainId, ErrorCode.INVALID_TRAIN_ID);
        }
    }

    /**
     * 处理车次列表查询（购票终端 → 核心）
     */
    // 完善车次列表查询
    private SocketMessage handleQueryTrainList(SocketMessage request) {
        System.out.println("📋 处理车次列表查询，当前车次数量: " + mockTrains.size());

        // 打印所有车次信息用于调试
        for (Train train : mockTrains.values()) {
            System.out.println("🚄 " + train.getTrainId() + " - " + train.getTrainName() +
                    " [" + train.getFromStation() + " → " + train.getToStation() + "]");
        }

        return request.createResponse(new ArrayList<>(mockTrains.values()));
    }

    /**
     * 处理锁票请求（购票终端 → 核心） - 核心业务！
     */
    /**
     * 处理锁票请求（购票终端 → 核心）
     */
    private SocketMessage handleLockTicketRequest(SocketMessage request) {
        System.out.println("🎫 处理锁票请求");

        try {
            // 解析购票请求数据
            PurchaseRequest purchaseRequest = JsonUtils.fromJson(
                    JsonUtils.toJson(request.getData()), PurchaseRequest.class);

            // 参数验证
            if (purchaseRequest == null || !purchaseRequest.isValid()) {
                return createErrorResponse("无效的购票请求", ErrorCode.INVALID_PASSENGER_COUNT);
            }

            // 🔧 修复关键：使用真实的TicketManager处理锁票
            System.out.println("🔍 开始调用TicketManager.processLockRequest...");
            LockResult lockResult = ticketManager.processLockRequest(purchaseRequest);

            if (lockResult.isSuccess()) {
                System.out.println("✅ 真实锁票成功: " + lockResult.getOrderId() +
                        " for " + purchaseRequest.getPassengerCount() + " passengers");
            } else {
                System.out.println("❌ 真实锁票失败: " + lockResult.getMessage());
            }

            return request.createResponse(lockResult);

        } catch (Exception e) {
            System.err.println("❌ 锁票请求处理失败: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse("锁票请求处理失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理确认购票（购票终端 → 核心）
     */
    private SocketMessage handleConfirmPurchase(SocketMessage request) {
        try {
            Object data = request.getData();
            System.out.println("💰 处理确认购票，数据类: " + (data != null ? data.getClass().getName() : "null"));

            String orderId = null;

            // 🔧 优化：使用JsonUtils安全解析
            if (data instanceof Map) {
                String jsonData = JsonUtils.toJson(data);
                Map<String, String> paymentData = JsonUtils.safeFromJson(jsonData,
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});

                if (paymentData != null) {
                    orderId = paymentData.get("orderId");
                    System.out.println("💰 处理确认购票: " + orderId);

                    System.out.println("🔍 支付确认详情:");
                    System.out.println("  - 订单号: " + orderId);
                    System.out.println("  - 支付时间: " + paymentData.get("paymentTime"));
                    System.out.println("  - 支付方式: " + paymentData.get("paymentMethod"));
                    System.out.println("  - 终端ID: " + paymentData.get("terminalId"));
                }
            } else {
                System.out.println("💰 处理确认购票，数据格式: " + data);
                return createErrorResponse("支付数据格式错误", ErrorCode.SYSTEM_ERROR);
            }

            // 🔧 修复关键：实际调用TicketManager进行支付确认
            if (orderId != null && !orderId.trim().isEmpty()) {
                System.out.println("🔍 开始调用TicketManager.confirmPayment...");

                // 🆕 添加详细调试：检查TicketManager状态
                System.out.println("🔍 TicketManager状态: " + ticketManager.getManagerStatus());

                boolean paymentResult = ticketManager.confirmPayment(orderId);
                System.out.println("🔍 TicketManager支付确认结果: " + paymentResult);

                if (paymentResult) {
                    System.out.println("✅ 支付确认成功 - 订单: " + orderId);

                    // 🔍 验证订单状态是否已更新
                    Order updatedOrder = ticketManager.queryOrderStatus(orderId);
                    if (updatedOrder != null) {
                        System.out.println("🔍 支付后订单状态验证: " + updatedOrder.getStatusDescription());
                    } else {
                        System.out.println("⚠️ 支付后订单查询返回null");
                    }
                } else {
                    System.out.println("❌ 支付确认失败 - 订单: " + orderId);

                    // 🆕 添加详细错误诊断
                    Order failedOrder = ticketManager.queryOrderStatus(orderId);
                    if (failedOrder == null) {
                        System.out.println("🔍 诊断: 订单在TicketManager中不存在");
                    } else {
                        System.out.println("🔍 诊断: 订单存在但状态为 " + failedOrder.getStatus() +
                                ", 是否超时: " + failedOrder.isLockExpired());
                    }
                }

                return request.createResponse(paymentResult);
            } else {
                System.out.println("❌ 支付确认失败 - 订单号为空或无效");
                return request.createResponse(false);
            }

        } catch (Exception e) {
            System.err.println("❌ 确认购票处理失败: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse("确认购票失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理取消订单（购票终端 → 核心）
     */
    private SocketMessage handleCancelOrder(SocketMessage request) {
        try {
            // 🔧 修复：正确处理取消数据
            Object data = request.getData();
            System.out.println("❌ 处理取消订单，数据类: " + (data != null ? data.getClass().getName() : "null"));

            String orderId = null;

            // 🔧 修复：使用JsonUtils安全解析数据
            if (data instanceof Map) {
                // 安全方式1：使用JsonUtils转换
                String jsonData = JsonUtils.toJson(data);
                Map<String, String> cancelData = JsonUtils.safeFromJson(jsonData,
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});

                if (cancelData != null) {
                    orderId = cancelData.get("orderId");
                    System.out.println("❌ 处理取消订单: " + orderId);
                }
            } else if (data instanceof String) {
                // 安全方式2：直接解析字符串
                Map<String, String> cancelData = JsonUtils.safeFromJson((String) data,
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});
                if (cancelData != null) {
                    orderId = cancelData.get("orderId");
                }
            }

            if (orderId == null || orderId.trim().isEmpty()) {
                System.err.println("❌ 取消订单失败：订单ID为空或无效");
                return createErrorResponse("订单ID不能为空", ErrorCode.INVALID_PARAMETER);
            }

            // 🔧 修复关键：调用真实的TicketManager取消订单
            System.out.println("🔍 开始调用TicketManager.cancelOrder...");
            boolean cancelResult = ticketManager.cancelOrder(orderId);

            if (cancelResult) {
                System.out.println("✅ 取消订单成功 - 订单: " + orderId);

                // 🔍 验证订单状态是否已更新
                Order cancelledOrder = ticketManager.queryOrderStatus(orderId);
                if (cancelledOrder != null) {
                    System.out.println("🔍 取消后订单状态验证: " + cancelledOrder.getStatusDescription());
                }
            } else {
                System.out.println("❌ 取消订单失败 - 订单: " + orderId);

                // 🆕 添加详细错误诊断
                Order failedOrder = ticketManager.queryOrderStatus(orderId);
                if (failedOrder == null) {
                    System.out.println("🔍 诊断: 订单在TicketManager中不存在");
                } else {
                    System.out.println("🔍 诊断: 订单存在但状态为 " + failedOrder.getStatus() +
                            ", 是否可以取消: " + failedOrder.canBeCancelled());
                }
            }

            return request.createResponse(cancelResult);

        } catch (Exception e) {
            System.err.println("❌ 取消订单处理失败: " + e.getMessage());
            return createErrorResponse("取消订单失败", ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理订单状态查询（购票终端 → 核心）
     */
    private SocketMessage handleQueryOrderStatus(SocketMessage request) {
        try {
            // 解析查询数据
            Object data = request.getData();
            System.out.println("📝 处理订单状态查询，数据类: " + (data != null ? data.getClass().getName() : "null"));

            String orderId = "UNKNOWN";
            // 🔧 优化：使用JsonUtils安全解析
            if (data instanceof Map) {
                String jsonData = JsonUtils.toJson(data);
                Map<String, String> queryData = JsonUtils.safeFromJson(jsonData,
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, String>>() {});

                if (queryData != null) {
                    orderId = queryData.get("orderId");
                }
            }

            System.out.println("📝 处理订单状态查询: " + orderId);

            // 🔧 修复关键：使用真实的TicketManager查询订单状态
            System.out.println("🔍 开始调用TicketManager.queryOrderStatus...");
            Order realOrder = ticketManager.queryOrderStatus(orderId);

            if (realOrder != null) {
                System.out.println("✅ 真实订单查询成功: " + orderId + " 状态: " + realOrder.getStatus());
                return request.createResponse(realOrder);
            } else {
                System.out.println("❌ 真实订单查询失败，订单不存在: " + orderId);

                // 后备：返回Mock订单（兼容性）
                Order mockOrder = new Order();
                mockOrder.setOrderId(orderId);
                mockOrder.setStatus(com.bupt.ticket.common.constants.OrderStatus.PENDING_PAYMENT);
                mockOrder.setCreateTime(java.time.LocalDateTime.now());
                mockOrder.setLockTimeout(java.time.LocalDateTime.now().plusMinutes(15));

                System.out.println("⚠️ 使用Mock订单作为后备: " + orderId);
                return request.createResponse(mockOrder);
            }

        } catch (Exception e) {
            System.err.println("❌ 订单状态查询处理失败: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse("订单状态查询失败", ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理刷新票务信息（购票终端 → 核心）
     */
    private SocketMessage handleRefreshTicketInfo(SocketMessage request) {
        System.out.println("🔄 处理刷新票务信息");

        // 返回所有车次的简要信息（用于终端显示）
        Map<String, Object> ticketInfo = new HashMap<>();
        ticketInfo.put("trains", mockTrains.values());
        ticketInfo.put("lastUpdate", java.time.LocalDateTime.now().toString());
        ticketInfo.put("totalTrains", mockTrains.size());

        return request.createResponse(ticketInfo);
    }

    /**
     * 处理心跳检测
     */
    private SocketMessage handleHeartbeat(SocketMessage request) {
        // 心跳已在ClientHandler中处理，这里直接返回成功
        return request.createResponse("alive");
    }

    /**
     * 处理终端注册
     */
    private SocketMessage handleTerminalRegister(SocketMessage request) {
        try {
            // 🔧 修复：正确处理复杂对象类型
            Object data = request.getData();
            String terminalId = request.getSource(); // 直接从source获取终端ID

            System.out.println("📝 处理终端注册: " + terminalId);

            // 记录接收到的数据类型，便于调试
            System.out.println("📦 注册数据类: " + (data != null ? data.getClass().getName() : "null"));
            System.out.println("📦 注册数据内容: " + data);

            // Mock注册成功
            return request.createResponse("终端注册成功");

        } catch (Exception e) {
            System.err.println("❌ 终端注册处理失败: " + e.getMessage());
            return createErrorResponse("终端注册失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    // 新增处理器实现
    private SocketMessage handleQueryTrainsByDate(SocketMessage request) {
        System.out.println("📅 处理按日期查询车次请求");

        // 🔧 修复：提取查询日期参数
        String queryDate = extractTravelDateFromRequest(request);
        System.out.println("🔍 查询日期参数: " + queryDate);

        // 🔧 修复：按日期过滤车次
        List<Train> filteredTrains = filterTrainsByDate(queryDate);

        System.out.println("✅ 按日期查询完成 - 查询日期: " + queryDate +
                ", 匹配车次: " + filteredTrains.size() + "/" + mockTrains.size());

        return request.createResponse(filteredTrains);
    }

    private SocketMessage handleQueryOrdersByTerminal(SocketMessage request) {
        try {
            System.out.println("📋 处理查询终端订单请求");

            // 🔧 修复：从多个可能的位置获取终端ID
            String terminalId = extractTerminalIdFromRequest(request);

            if (terminalId == null || terminalId.trim().isEmpty()) {
                System.err.println("❌ 查询终端订单失败：无法获取终端ID");
                return createErrorResponse("终端ID不能为空", ErrorCode.INVALID_PARAMETER);
            }

            System.out.println("🔍 查询终端订单，终端ID: " + terminalId);

            // 🔧 修复：调用真实的OrderManager查询
            OrderManager orderManager = OrderManager.getInstance();
            List<Order> orders = orderManager.getOrdersByTerminal(terminalId);

            System.out.println("✅ 查询终端订单成功，订单数量: " + orders.size());

            // 🔍 调试：打印订单详情
            for (Order order : orders) {
                System.out.println("  - 订单: " + order.getOrderId() + " 状态: " + order.getStatus());
            }

            return request.createResponse(orders);

        } catch (Exception e) {
            System.err.println("❌ 查询终端订单失败: " + e.getMessage());
            e.printStackTrace();
            return createErrorResponse("查询终端订单失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 从请求中提取终端ID
     */
    private String extractTerminalIdFromRequest(SocketMessage request) {
        // 方式1：从source字段获取
        String terminalId = request.getSource();
        if (terminalId != null && !terminalId.trim().isEmpty()) {
            System.out.println("🔍 从source字段获取终端ID: " + terminalId);
            return terminalId;
        }

        // 方式2：从data中获取
        Object data = request.getData();
        if (data instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, String> queryData = (Map<String, String>) data;
            terminalId = queryData.get("terminalId");
            if (terminalId != null && !terminalId.trim().isEmpty()) {
                System.out.println("🔍 从data字段获取终端ID: " + terminalId);
                return terminalId;
            }
        }

        System.err.println("❌ 无法从请求中提取终端ID");
        System.err.println("  - Source: " + request.getSource());
        System.err.println("  - Data: " + request.getData());
        System.err.println("  - Data类型: " + (data != null ? data.getClass().getName() : "null"));

        return null;
    }

    // ==================== 工具方法 ====================

    /**
     * 创建错误响应
     */
    private SocketMessage createErrorResponse(String message, ErrorCode errorCode) {
        Map<String, Object> errorData = new HashMap<>();
        errorData.put("errorCode", errorCode.name());
        errorData.put("errorMessage", message);

        SocketMessage errorResponse = new SocketMessage(MessageType.ERROR_RESPONSE, errorData);
        return errorResponse;
    }

    /**
     * 设置真实业务服务（后期集成时使用）
     */
    public void setTicketService(Object ticketService) {
        this.ticketService = ticketService;
    }

    public void setOrderService(Object orderService) {
        this.orderService = orderService;
    }

    /**
     * 获取Mock数据（用于测试）
     */
    public Map<String, Train> getMockTrains() {
        return mockTrains;
    }

    /**
     * 从请求中提取乘车日期
     */
    private String extractTravelDateFromRequest(SocketMessage request) {
        try {
            Object data = request.getData();
            if (data instanceof Map) {
                @SuppressWarnings("unchecked")
                Map<String, String> queryData = (Map<String, String>) data;
                return queryData.get("travelDate");
            }
            return null;
        } catch (Exception e) {
            System.err.println("❌ 提取乘车日期失败: " + e.getMessage());
            return null;
        }
    }

    /**
     * 按日期过滤车次
     */
    private List<Train> filterTrainsByDate(String queryDate) {
        List<Train> filteredTrains = new ArrayList<>();

        // 如果查询日期为空，返回所有车次
        if (queryDate == null || queryDate.trim().isEmpty()) {
            System.out.println("⚠️ 查询日期为空，返回所有车次");
            return new ArrayList<>(mockTrains.values());
        }

        // 按日期过滤车次
        for (Train train : mockTrains.values()) {
            String trainDate = train.getTravelDate();

            // 如果车次日期为空或者匹配查询日期，则包含
            if (trainDate == null || trainDate.equals(queryDate)) {
                filteredTrains.add(train);
            }
        }

        // 🔍 添加调试信息
        System.out.println("🔍 过滤结果:");
        System.out.println("  - 查询日期: " + queryDate);
        System.out.println("  - 总车次: " + mockTrains.size());
        System.out.println("  - 匹配车次: " + filteredTrains.size());
        for (Train train : filteredTrains) {
            System.out.println("    * " + train.getTrainId() + " - 日期: " + train.getTravelDate());
        }

        return filteredTrains;
    }

    // ==================== 内部接口定义 ====================

    /**
     * 消息处理器函数式接口
     */
    @FunctionalInterface
    private interface MessageHandler {
        SocketMessage handle(SocketMessage request);
    }

    // ==================== 添加连接管理方法 ====================
    public void connect() throws IOException {
        if (connected) {
            System.out.println("⚠️ 连接已建立，跳过重复连接");
            return;
        }

        try {
            this.socket = new Socket(host, port);
            this.socket.setSoTimeout(5000); // 5秒读取超时
            this.out = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
            this.in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), "UTF-8"));
            this.connected = true;

            System.out.println("🔗 建立长连接: " + host + ":" + port);

        } catch (IOException e) {
            this.connected = false;
            System.err.println("❌ 连接建立失败: " + e.getMessage());
            throw e;
        }
    }

    public void disconnect() {
        try {
            if (in != null) {
                in.close();
                in = null;
            }
            if (out != null) {
                out.close();
                out = null;
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
                socket = null;
            }
            connected = false;
            System.out.println("🔌 断开长连接");
        } catch (IOException e) {
            System.err.println("❌ 断开连接时出错: " + e.getMessage());
        }
    }

    public SocketMessage sendRequest(SocketMessage request) throws IOException {

        // 🔧 真实模式：确保连接有效
        if (!connected) {
            System.out.println("🔄 连接未建立，尝试重新连接...");
            connect();
        }

        try {
            // 发送请求
            String requestJson = JsonUtils.toJson(request);
            System.out.println("📤 发送请求: " + request.getType());
            out.println(requestJson);

            // 接收响应
            String responseJson = in.readLine();
            if (responseJson == null) {
                throw new IOException("服务器无响应，连接可能已断开");
            }

            SocketMessage response = JsonUtils.fromJson(responseJson, SocketMessage.class);
            System.out.println("📥 收到响应: " + response.getType());
            return response;

        } catch (SocketTimeoutException e) {
            System.err.println("⏰ 读取响应超时");
            throw new IOException("读取响应超时", e);
        } catch (IOException e) {
            // 连接异常，标记为断开状态
            connected = false;
            System.err.println("❌ 通信异常: " + e.getMessage());
            throw e;
        }
    }

    /**
     * 检查连接状态
     */
    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed() && socket.isConnected();
    }

    /**
     * 重新连接（连接异常时调用）
     */
    public boolean reconnect() {
        disconnect(); // 先清理旧连接
        try {
            connect();
            return true;
        } catch (IOException e) {
            System.err.println("❌ 重新连接失败: " + e.getMessage());
            return false;
        }
    }

}