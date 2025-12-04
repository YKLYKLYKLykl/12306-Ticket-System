package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.models.Order;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.core.manager.TicketManager;
import com.bupt.ticket.core.service.OrderService;
import com.bupt.ticket.core.service.OrderServiceImpl;
import com.bupt.ticket.core.service.TicketService;
import com.bupt.ticket.core.service.TicketServiceImpl;

import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 票务服务Socket适配器 - 最终修复版
 * 修复了 Train 构造函数参数不匹配的问题
 */
public class TicketServiceSocketAdapter {

    private OrderService orderService;
    private final Map<String, Train> mockTrains = new ConcurrentHashMap<>();
    private final Map<MessageType, MessageHandler> messageHandlers = new HashMap<>();
    private final TicketManager ticketManager;

    public TicketServiceSocketAdapter() {
        this.ticketManager = TicketManager.getInstance();
        this.orderService = new OrderServiceImpl();

        initializeMessageHandlers();
        if (isMockMode()) {
            initializeMockData();
        }
    }

    private boolean isMockMode() {
        try {
            Class<?> cls = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = cls.getMethod("useMock");
            return (Boolean) method.invoke(null);
        } catch (Exception e) {
            return true;
        }
    }

    private void initializeMessageHandlers() {
        messageHandlers.put(MessageType.SYNC_TRAIN_INFO, this::handleSyncTrainInfo);
        messageHandlers.put(MessageType.ADD_NEW_TRAIN, this::handleAddNewTrain);
        messageHandlers.put(MessageType.QUERY_TRAIN_INVENTORY, this::handleQueryTrainInventory);
        messageHandlers.put(MessageType.SOURCE_REGISTER, this::handleSourceRegister);

        messageHandlers.put(MessageType.QUERY_TRAIN_LIST, this::handleQueryTrainList);
        messageHandlers.put(MessageType.LOCK_TICKET_REQUEST, this::handleLockTicketRequest);
        messageHandlers.put(MessageType.CONFIRM_PURCHASE, this::handleConfirmPurchase);
        messageHandlers.put(MessageType.CANCEL_ORDER, this::handleCancelOrder);
        messageHandlers.put(MessageType.QUERY_ORDER_STATUS, this::handleQueryOrderStatus);
        messageHandlers.put(MessageType.REFRESH_TICKET_INFO, this::handleRefreshTicketInfo);

        messageHandlers.put(MessageType.REFUND_REQUEST, this::handleRefundRequest);
        messageHandlers.put(MessageType.QUERY_REFUND_POLICY, this::handleQueryRefundPolicy);
        messageHandlers.put(MessageType.QUERY_REFUNDABLE_ORDERS, this::handleQueryRefundableOrders);

        messageHandlers.put(MessageType.HEARTBEAT, this::handleHeartbeat);
        messageHandlers.put(MessageType.TERMINAL_REGISTER, this::handleTerminalRegister);
        messageHandlers.put(MessageType.QUERY_TRAINS_BY_DATE, this::handleQueryTrainsByDate);
        messageHandlers.put(MessageType.QUERY_ORDERS_BY_TERMINAL, this::handleQueryOrdersByTerminal);
    }

    private void initializeMockData() {
        String today = java.time.LocalDate.now().toString();

        Train t = new Train(
                "G101", "复兴号", "北京南", "上海虹桥", "08:00", "12:00",
                today, today, "高铁", 1000
        );

        // 确保库存充足，以配合算法分配
        t.setSeatInventory(new HashMap<String, Integer>() {{
            put("二等座", 300); // 3-8车
            put("一等座", 50);  // 2车
            put("商务座", 20);  // 1车
        }});

        // 设置车厢数和排数，给算法提供空间
        t.setCarriageCount(8);
        t.setRowCount(20);

        ticketManager.addOrUpdateTrain(t);
        mockTrains.put("G101", t);
    }

    // --- 处理器实现 ---

    private SocketMessage handleRefundRequest(SocketMessage request) {
        System.out.println("💸 [Server] 处理退票申请");
        try {
            Map<String, String> data = JsonUtils.safeFromJson(JsonUtils.toJson(request.getData()),
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String,String>>(){});
            String orderId = data != null ? data.get("orderId") : null;
            if (orderId == null) return createErrorResponse("订单ID缺失", ErrorCode.INVALID_PARAMETER);

            RefundResult result = orderService.processRefund(orderId);
            return request.createResponse(result);
        } catch (Exception e) {
            e.printStackTrace();
            return createErrorResponse("退票异常: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    private SocketMessage handleQueryRefundableOrders(SocketMessage request) {
        System.out.println("🔍 [Server] 查询可退票订单");
        try {
            String terminalId = extractTerminalIdFromRequest(request);
            List<Order> orders = orderService.getRefundableOrders(terminalId);
            return request.createResponse(orders);
        } catch (Exception e) {
            e.printStackTrace();
            return createErrorResponse("查询失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR);
        }
    }

    private SocketMessage handleQueryRefundPolicy(SocketMessage request) {
        RefundPolicy policy = new RefundPolicy(true, "发车前2小时", 0.2, "标准退票");
        return request.createResponse(policy);
    }

    // --- 其他处理器 ---
    private SocketMessage handleSourceRegister(SocketMessage req) { return req.createResponse("OK"); }
    private SocketMessage handleTerminalRegister(SocketMessage req) { return req.createResponse("OK"); }
    private SocketMessage handleHeartbeat(SocketMessage req) { return req.createResponse("alive"); }

    private SocketMessage handleSyncTrainInfo(SocketMessage req) {
        Train t = JsonUtils.fromJson(JsonUtils.toJson(req.getData()), Train.class);
        if (t != null) { ticketManager.addOrUpdateTrain(t); mockTrains.put(t.getTrainId(), t); }
        return req.createResponse("OK");
    }
    private SocketMessage handleAddNewTrain(SocketMessage req) { return handleSyncTrainInfo(req); }

    private SocketMessage handleQueryTrainList(SocketMessage req) { return req.createResponse(ticketManager.getAllTrains()); }

    private SocketMessage handleQueryTrainsByDate(SocketMessage req) {
        String date = extractTravelDateFromRequest(req);
        List<Train> all = ticketManager.getAllTrains();
        List<Train> res = new ArrayList<>();
        for(Train t : all) {
            if(date == null || t.getTravelDate() == null || t.getTravelDate().equals(date)) res.add(t);
        }
        return req.createResponse(res);
    }

    private SocketMessage handleLockTicketRequest(SocketMessage req) {
        PurchaseRequest pr = JsonUtils.fromJson(JsonUtils.toJson(req.getData()), PurchaseRequest.class);

        // 【修改】创建TicketService实例，通过服务层路由
        TicketService ticketService = new TicketServiceImpl();
        LockResult result = ticketService.processLockRequest(pr);  // ✅ 通过Service路由

        return req.createResponse(result);
    }

    private SocketMessage handleConfirmPurchase(SocketMessage req) {
        Map<String, String> d = JsonUtils.safeFromJson(JsonUtils.toJson(req.getData()), new com.fasterxml.jackson.core.type.TypeReference<Map<String,String>>(){});
        return req.createResponse(ticketManager.confirmPayment(d.get("orderId")));
    }

    private SocketMessage handleCancelOrder(SocketMessage req) {
        Map<String, String> d = JsonUtils.safeFromJson(JsonUtils.toJson(req.getData()), new com.fasterxml.jackson.core.type.TypeReference<Map<String,String>>(){});
        return req.createResponse(ticketManager.cancelOrder(d.get("orderId")));
    }

    private SocketMessage handleQueryOrderStatus(SocketMessage req) {
        Map<String, String> d = JsonUtils.safeFromJson(JsonUtils.toJson(req.getData()), new com.fasterxml.jackson.core.type.TypeReference<Map<String,String>>(){});
        Order o = ticketManager.queryOrderStatus(d.get("orderId"));
        return o != null ? req.createResponse(o) : createErrorResponse("Not Found", ErrorCode.ORDER_NOT_FOUND);
    }

    private SocketMessage handleQueryOrdersByTerminal(SocketMessage req) {
        String tid = extractTerminalIdFromRequest(req);
        return req.createResponse(orderService.getOrdersByTerminal(tid));
    }

    private SocketMessage handleQueryTrainInventory(SocketMessage req) { return req.createResponse(new HashMap<>()); }
    private SocketMessage handleRefreshTicketInfo(SocketMessage req) { return req.createResponse(new HashMap<>()); }

    // --- 工具 ---
    public SocketMessage handleMessage(SocketMessage req) {
        if (req == null) return createErrorResponse("Empty Request", ErrorCode.SYSTEM_ERROR);
        MessageHandler h = messageHandlers.get(req.getType());
        if (h != null) return h.handle(req);
        return createErrorResponse("Unknown Type: " + req.getType(), ErrorCode.SYSTEM_ERROR);
    }

    private SocketMessage createErrorResponse(String msg, ErrorCode code) {
        Map<String, Object> map = new HashMap<>(); map.put("errorMessage", msg); map.put("errorCode", code.name());
        return new SocketMessage(MessageType.ERROR_RESPONSE, map);
    }

    private String extractTerminalIdFromRequest(SocketMessage req) {
        if (req.getSource() != null && !req.getSource().equals("unknown")) return req.getSource();
        Object d = req.getData();
        if (d instanceof Map) return (String)((Map)d).get("terminalId");
        return null;
    }

    private String extractTravelDateFromRequest(SocketMessage req) {
        Object d = req.getData();
        if (d instanceof Map) return (String)((Map)d).get("travelDate");
        return null;
    }

    @FunctionalInterface interface MessageHandler { SocketMessage handle(SocketMessage r); }
}