package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.models.PurchaseRequest;
import com.bupt.ticket.common.models.LockResult;
import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.utils.JsonUtils;

import java.util.HashMap;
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

    /**
     * 构造函数 - 初始化消息处理器
     */
    public TicketServiceSocketAdapter() {
        initializeMessageHandlers();
        initializeMockData();
    }

    /**
     * 初始化消息处理器映射
     */
    private void initializeMessageHandlers() {
        // 票源系统消息处理
        messageHandlers.put(MessageType.SYNC_TRAIN_INFO, this::handleSyncTrainInfo);
        messageHandlers.put(MessageType.ADD_NEW_TRAIN, this::handleAddNewTrain);
        messageHandlers.put(MessageType.QUERY_TRAIN_INVENTORY, this::handleQueryTrainInventory);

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

    /**
     * 处理车次信息同步（票源系统 → 核心）
     */
    private SocketMessage handleSyncTrainInfo(SocketMessage request) {
        System.out.println("🔄 处理车次信息同步请求");

        try {
            Train train = JsonUtils.fromJson(JsonUtils.toJson(request.getData()), Train.class);
            if (train != null && train.getTrainId() != null) {
                mockTrains.put(train.getTrainId(), train);
                System.out.println("✅ 同步车次信息: " + train.getTrainId());

                return request.createResponse("车次信息同步成功");
            } else {
                return createErrorResponse("无效的车次信息", ErrorCode.INVALID_TRAIN_ID);
            }
        } catch (Exception e) {
            return createErrorResponse("车次信息解析失败", ErrorCode.SYSTEM_ERROR);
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
    private SocketMessage handleQueryTrainList(SocketMessage request) {
        System.out.println("📋 处理车次列表查询");

        // 返回所有车次列表
        return request.createResponse(mockTrains.values());
    }

    /**
     * 处理锁票请求（购票终端 → 核心） - 核心业务！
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

            // Mock锁票逻辑
            String trainId = purchaseRequest.getTrainId();
            String seatType = purchaseRequest.getSeatType();
            int passengerCount = purchaseRequest.getPassengerCount();

            // 查找车次信息
            Train train = mockTrains.get(trainId);
            if (train == null) {
                return createErrorResponse("车次不存在", ErrorCode.INVALID_TRAIN_ID);
            }

            // 检查余票
            Integer availableSeats = train.getSeatInventory().get(seatType);
            if (availableSeats == null) {
                return createErrorResponse("席位类型不存在", ErrorCode.INVALID_SEAT_TYPE);
            }

            // Mock锁票成功
            if (availableSeats < passengerCount) {
                return createErrorResponse("余票不足", ErrorCode.TICKET_NOT_AVAILABLE);
            }

            // Mock锁票成功
            String mockOrderId = "ORDER_" + System.currentTimeMillis();
            LockResult lockResult = new LockResult(true, mockOrderId, "锁票成功", 60);

            System.out.println("✅ Mock锁票成功: " + mockOrderId + " for " + passengerCount + " passengers");

            return request.createResponse(lockResult);

        } catch (Exception e) {
            return createErrorResponse("锁票请求处理失败", ErrorCode.SYSTEM_ERROR);
        }
    }

    /**
     * 处理确认购票（购票终端 → 核心）
     */
    private SocketMessage handleConfirmPurchase(SocketMessage request) {
        String orderId = (String) request.getData();
        System.out.println("💰 处理确认购票: " + orderId);

        // Mock支付成功
        return request.createResponse("支付成功");
    }

    /**
     * 处理取消订单（购票终端 → 核心）
     */
    private SocketMessage handleCancelOrder(SocketMessage request) {
        String orderId = (String) request.getData();
        System.out.println("❌ 处理取消订单: " + orderId);

        // Mock取消成功
        return request.createResponse("订单取消成功");
    }

    /**
     * 处理订单状态查询（购票终端 → 核心）
     */
    private SocketMessage handleQueryOrderStatus(SocketMessage request) {
        String orderId = (String) request.getData();
        System.out.println("📝 处理订单状态查询: " + orderId);

        // Mock订单状态
        Map<String, String> status = new HashMap<>();
        status.put("orderId", orderId);
        status.put("status", "PENDING_PAYMENT");
        status.put("createTime", java.time.LocalDateTime.now().toString());

        return request.createResponse(status);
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
        String terminalId = (String) request.getData();
        System.out.println("📝 处理终端注册: " + terminalId);

        // Mock注册成功
        return request.createResponse("终端注册成功");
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

    // ==================== 内部接口定义 ====================

    /**
     * 消息处理器函数式接口
     */
    @FunctionalInterface
    private interface MessageHandler {
        SocketMessage handle(SocketMessage request);
    }
}