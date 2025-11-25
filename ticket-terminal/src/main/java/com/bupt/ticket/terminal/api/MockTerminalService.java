package com.bupt.ticket.terminal.api;

import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.terminal.config.TerminalConfig;

import java.util.*;
import java.time.LocalDateTime;
import java.util.concurrent.*;
import java.util.Random;

/**
 * Mock终端服务 - 用于单机开发和测试
 */
public class MockTerminalService implements TerminalService {

    private final Random random = new Random();
    private TerminalStatus terminalStatus;
    private Map<String, Train> mockTrains;
    private Map<String, Order> mockOrders;
    private Map<String, RefundPolicy> refundPolicies;
    private OrderTimeoutMonitor timeoutMonitor;

    public MockTerminalService() {
        initializeMockData();
        // 启动超时监控，每10秒检查一次
        this.timeoutMonitor = new OrderTimeoutMonitor(10);
        this.timeoutMonitor.start();
    }

    private void initializeMockData() {
        // 初始化终端状态
        this.terminalStatus = new TerminalStatus();
        this.terminalStatus.setTerminalId(TerminalConfig.TERMINAL_ID);
        this.terminalStatus.setTerminalType(TerminalConfig.TERMINAL_TYPE.name());
        this.terminalStatus.setOnline(true);
        this.terminalStatus.setStartTime(java.time.LocalDateTime.now());

        // 初始化模拟车次数据
        this.mockTrains = new HashMap<>();
        this.mockOrders = new HashMap<>();
        this.refundPolicies = new HashMap<>();

        // 初始化车次数据
        initializeTrains();
        // 初始化退票策略
        initializeRefundPolicies();
        // 初始化测试订单
        initializeTestOrders();
    }

    private void initializeTrains() {
        Train train1 = new Train();
        train1.setTrainId("G101");
        train1.setTrainName("京沪高铁");
        train1.setFromStation("北京南");
        train1.setToStation("上海虹桥");
        train1.setDepartureTime("08:00");
        train1.setArrivalTime("13:00");
        train1.setBasePrice(553.0);

        Map<String, Integer> inventory1 = new HashMap<>();
        inventory1.put("二等座", 50);
        inventory1.put("一等座", 20);
        inventory1.put("商务座", 5);
        train1.setSeatInventory(inventory1);

        Train train2 = new Train();
        train2.setTrainId("G202");
        train2.setTrainName("京广高铁");
        train2.setFromStation("北京西");
        train2.setToStation("广州南");
        train2.setDepartureTime("09:30");
        train2.setArrivalTime("17:30");
        train2.setBasePrice(862.0);

        Map<String, Integer> inventory2 = new HashMap<>();
        inventory2.put("二等座", 30);
        inventory2.put("一等座", 10);
        train2.setSeatInventory(inventory2);

        mockTrains.put("G101", train1);
        mockTrains.put("G202", train2);
    }

    private void initializeRefundPolicies() {
        // 设置退票策略
        RefundPolicy policy1 = new RefundPolicy(true, "发车前2小时", 0.2, "发车前2小时可退票，收取20%手续费");
        policy1.setTrainId("G101");
        policy1.setSeatType("二等座");
        refundPolicies.put("G101_二等座", policy1);

        RefundPolicy policy2 = new RefundPolicy(true, "发车前4小时", 0.1, "发车前4小时可退票，收取10%手续费");
        policy2.setTrainId("G101");
        policy2.setSeatType("一等座");
        refundPolicies.put("G101_一等座", policy2);

        RefundPolicy policy3 = new RefundPolicy(false, "发车前", 0.0, "特价票不可退票");
        policy3.setTrainId("G101");
        policy3.setSeatType("商务座");
        refundPolicies.put("G101_商务座", policy3);

        // 默认策略
        RefundPolicy defaultPolicy = new RefundPolicy(true, "发车前2小时", 0.15, "默认退票规则");
        refundPolicies.put("DEFAULT", defaultPolicy);
    }

    private void initializeTestOrders() {
        // 创建一些测试用的已支付订单
        PurchaseRequest request1 = new PurchaseRequest();
        request1.setTerminalId("TEST_TERMINAL");
        request1.setTrainId("G101");
        request1.setSeatType("二等座");
        request1.setPassengerCount(2);

        Order order1 = new Order("ORDER_REFUND_001", "TEST_TERMINAL", request1);
        order1.setStatus(OrderStatus.PAID);
        order1.setTotalAmount(1106.0);
        mockOrders.put("ORDER_REFUND_001", order1);

        PurchaseRequest request2 = new PurchaseRequest();
        request2.setTerminalId("TEST_TERMINAL");
        request2.setTrainId("G101");
        request2.setSeatType("一等座");
        request2.setPassengerCount(1);

        Order order2 = new Order("ORDER_REFUND_002", "TEST_TERMINAL", request2);
        order2.setStatus(OrderStatus.PAID);
        order2.setTotalAmount(829.5);
        mockOrders.put("ORDER_REFUND_002", order2);
    }

    @Override
    public boolean registerTerminal() {
        terminalStatus.setOnline(true);
        terminalStatus.updateHeartbeat();
        System.out.println("✅ Mock终端注册成功");
        return true;
    }

    @Override
    public List<Train> refreshTrainList() {
        terminalStatus.updateHeartbeat();
        List<Train> trains = new ArrayList<>(mockTrains.values());
        System.out.println("✅ Mock刷新车次列表成功，数量: " + trains.size());
        return trains;
    }

    @Override
    public LockResult lockTickets(PurchaseRequest request) {
        terminalStatus.updateHeartbeat();

        // 模拟锁票逻辑
        String trainId = request.getTrainId();
        String seatType = request.getSeatType();
        int count = request.getPassengerCount();

        Train train = mockTrains.get(trainId);
        if (train == null) {
            return LockResult.failure("车次不存在", "TRAIN_NOT_FOUND");
        }

        Integer available = train.getSeatInventory().get(seatType);
        if (available == null || available < count) {
            return LockResult.failure("余票不足", "TICKET_NOT_AVAILABLE");
        }

        // 模拟锁票成功
        String orderId = "MOCK_ORDER_" + System.currentTimeMillis();
        train.getSeatInventory().put(seatType, available - count);

        // 创建模拟订单
        Order order = new Order();
        order.setOrderId(orderId);
        order.setTerminalId(request.getTerminalId());
        order.setRequest(request);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setCreateTime(LocalDateTime.now());
        order.setLockTimeout(LocalDateTime.now().plusSeconds(60)); // 60秒超时
        order.setTotalAmount(calculateOrderAmount(request));

        mockOrders.put(orderId, order);

        // 添加到超时监控
        timeoutMonitor.addOrder(order);

        System.out.println("✅ Mock锁票成功 - 订单:" + orderId);
        return LockResult.success(orderId, "锁票成功", 60);
    }

    @Override
    public boolean confirmPurchase(String orderId) {
        terminalStatus.updateHeartbeat();

        Order order = mockOrders.get(orderId);
        if (order == null) {
            System.out.println("❌ Mock确认购票失败 - 订单不存在:" + orderId);
            return false;
        }

        // 检查是否超时
        if (order.isLockExpired()) {
            System.out.println("❌ Mock确认购票失败 - 订单已超时:" + orderId);
            order.setStatus(OrderStatus.TIMEOUT);
            timeoutMonitor.removeOrder(orderId);
            return false;
        }

        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            order.setStatus(OrderStatus.PAID);
            order.setPayTime(LocalDateTime.now());
            timeoutMonitor.removeOrder(orderId);
            System.out.println("✅ Mock确认购票成功 - 订单:" + orderId);
            return true;
        }

        System.out.println("❌ Mock确认购票失败 - 订单状态异常:" + orderId);
        return false;
    }

    @Override
    public boolean cancelOrder(String orderId) {
        terminalStatus.updateHeartbeat();

        Order order = mockOrders.get(orderId);
        if (order != null && order.canBeCancelled()) {
            // 恢复库存
            Train train = mockTrains.get(order.getRequest().getTrainId());
            if (train != null) {
                String seatType = order.getRequest().getSeatType();
                Integer current = train.getSeatInventory().get(seatType);
                if (current != null) {
                    train.getSeatInventory().put(seatType, current + order.getRequest().getPassengerCount());
                }
            }

            order.setStatus(OrderStatus.CANCELLED);
            timeoutMonitor.removeOrder(orderId);
            System.out.println("✅ Mock取消订单成功 - 订单:" + orderId);
            return true;
        }
        System.out.println("❌ Mock取消订单失败 - 订单:" + orderId);
        return false;
    }

    @Override
    public Order queryOrderStatus(String orderId) {
        terminalStatus.updateHeartbeat();

        Order order = mockOrders.get(orderId);
        if (order != null) {
            System.out.println("✅ Mock查询订单成功 - 订单:" + orderId);
        } else {
            System.out.println("❌ Mock查询订单失败 - 订单不存在:" + orderId);
        }
        return order;
    }

    @Override
    public Train queryTrainDetail(String trainId) {
        terminalStatus.updateHeartbeat();
        return mockTrains.get(trainId);
    }

    @Override
    public boolean sendHeartbeat() {
        terminalStatus.updateHeartbeat();
        return true;
    }

    @Override
    public TerminalStatus getTerminalStatus() {
        return terminalStatus;
    }

    @Override
    public boolean checkSystemHealth() {
        return terminalStatus.isOnline();
    }

    @Override
    public List<Train> queryTrainsByDate(String travelDate) {
        System.out.println("✅ Mock: 按日期查询车次 - " + travelDate);

        List<Train> trains = new ArrayList<>();

        // 模拟不同车次数据
        String[][] trainData = {
                {"G101", "京沪高铁", "北京南", "上海虹桥", "08:00", "13:00"},
                {"G103", "京沪高铁", "北京南", "上海虹桥", "09:00", "14:00"},
                {"G201", "京广高铁", "北京西", "广州南", "10:00", "18:00"},
                {"G301", "京津城际", "北京南", "天津", "11:00", "11:30"},
                {"G401", "京沈高铁", "北京朝阳", "沈阳", "12:00", "16:00"}
        };

        String[] seatTypes = {"二等座", "一等座", "商务座"};

        for (String[] data : trainData) {
            Train train = new Train();
            train.setTrainId(data[0]);
            train.setTrainName(data[1]);
            train.setFromStation(data[2]);
            train.setToStation(data[3]);
            train.setDepartureTime(data[4]);
            train.setArrivalTime(data[5]);
            train.setTravelDate(travelDate); // 设置乘车日期
            train.setBasePrice(200 + random.nextInt(400)); // 200-600元

            // 设置席位库存
            for (String seatType : seatTypes) {
                train.getSeatInventory().put(seatType, 10 + random.nextInt(50)); // 10-60张
            }

            trains.add(train);
        }

        return trains;
    }

    @Override
    public List<Order> getAllOrdersByTerminal(String terminalId) throws Exception {
        terminalStatus.updateHeartbeat();

        // 模拟网络延迟
        Thread.sleep(300);

        List<Order> terminalOrders = new ArrayList<>();

        // 过滤出属于该终端的订单
        for (Order order : mockOrders.values()) {
            if (terminalId.equals(order.getTerminalId())) {
                terminalOrders.add(order);
            }
        }

        // 如果没有找到订单，创建一些模拟数据
        if (terminalOrders.isEmpty()) {
            terminalOrders = createMockOrdersForTerminal(terminalId);
        }

        // 按创建时间倒序排列（最新的在前）
        terminalOrders.sort((o1, o2) -> o2.getCreateTime().compareTo(o1.getCreateTime()));

        System.out.println("✅ Mock查询终端订单成功 - 终端:" + terminalId + " 数量:" + terminalOrders.size());
        return terminalOrders;
    }

    /**
     * 为指定终端创建模拟订单数据
     */
    private List<Order> createMockOrdersForTerminal(String terminalId) {
        List<Order> orders = new ArrayList<>();

        // 创建不同状态的模拟订单
        LocalDateTime now = LocalDateTime.now();

        // 1. 已支付订单
        PurchaseRequest paidRequest = new PurchaseRequest();
        paidRequest.setTerminalId(terminalId);
        paidRequest.setTrainId("G101");
        paidRequest.setTravelDate(java.time.LocalDate.now().plusDays(1).toString());
        paidRequest.setSeatType("二等座");
        paidRequest.setPassengerCount(2);

        Order paidOrder = new Order("MOCK_ORDER_PAID_" + System.currentTimeMillis(), terminalId, paidRequest);
        paidOrder.setStatus(OrderStatus.PAID);
        paidOrder.setTotalAmount(1106.0);
        paidOrder.setCreateTime(now.minusHours(3));
        paidOrder.setPayTime(now.minusHours(2));
        mockOrders.put(paidOrder.getOrderId(), paidOrder);
        orders.add(paidOrder);

        // 2. 待支付订单
        PurchaseRequest pendingRequest = new PurchaseRequest();
        pendingRequest.setTerminalId(terminalId);
        pendingRequest.setTrainId("G202");
        pendingRequest.setTravelDate(java.time.LocalDate.now().plusDays(2).toString());
        pendingRequest.setSeatType("一等座");
        pendingRequest.setPassengerCount(1);

        Order pendingOrder = new Order("MOCK_ORDER_PENDING_" + System.currentTimeMillis(), terminalId, pendingRequest);
        pendingOrder.setStatus(OrderStatus.PENDING_PAYMENT);
        pendingOrder.setTotalAmount(1293.0);
        pendingOrder.setCreateTime(now.minusMinutes(10));
        pendingOrder.setLockTimeout(now.plusMinutes(50)); // 50分钟后超时
        mockOrders.put(pendingOrder.getOrderId(), pendingOrder);

        // 添加到超时监控
        timeoutMonitor.addOrder(pendingOrder);
        orders.add(pendingOrder);

        // 3. 已取消订单
        PurchaseRequest cancelledRequest = new PurchaseRequest();
        cancelledRequest.setTerminalId(terminalId);
        cancelledRequest.setTrainId("K303");
        cancelledRequest.setTravelDate(java.time.LocalDate.now().plusDays(3).toString());
        cancelledRequest.setSeatType("硬座");
        cancelledRequest.setPassengerCount(3);

        Order cancelledOrder = new Order("MOCK_ORDER_CANCELLED_" + System.currentTimeMillis(), terminalId, cancelledRequest);
        cancelledOrder.setStatus(OrderStatus.CANCELLED);
        cancelledOrder.setTotalAmount(450.0);
        cancelledOrder.setCreateTime(now.minusDays(1));
        mockOrders.put(cancelledOrder.getOrderId(), cancelledOrder);
        orders.add(cancelledOrder);

        // 4. 超时订单
        PurchaseRequest timeoutRequest = new PurchaseRequest();
        timeoutRequest.setTerminalId(terminalId);
        timeoutRequest.setTrainId("D404");
        timeoutRequest.setTravelDate(java.time.LocalDate.now().plusDays(4).toString());
        timeoutRequest.setSeatType("软卧");
        timeoutRequest.setPassengerCount(2);

        Order timeoutOrder = new Order("MOCK_ORDER_TIMEOUT_" + System.currentTimeMillis(), terminalId, timeoutRequest);
        timeoutOrder.setStatus(OrderStatus.TIMEOUT);
        timeoutOrder.setTotalAmount(800.0);
        timeoutOrder.setCreateTime(now.minusHours(2));
        timeoutOrder.setLockTimeout(now.minusHours(1)); // 已超时
        mockOrders.put(timeoutOrder.getOrderId(), timeoutOrder);
        orders.add(timeoutOrder);

        // 5. 已退票订单
        PurchaseRequest refundedRequest = new PurchaseRequest();
        refundedRequest.setTerminalId(terminalId);
        refundedRequest.setTrainId("G101");
        refundedRequest.setTravelDate(java.time.LocalDate.now().plusDays(5).toString());
        refundedRequest.setSeatType("二等座");
        refundedRequest.setPassengerCount(1);

        Order refundedOrder = new Order("MOCK_ORDER_REFUNDED_" + System.currentTimeMillis(), terminalId, refundedRequest);
        refundedOrder.setStatus(OrderStatus.REFUNDED);
        refundedOrder.setTotalAmount(553.0);
        refundedOrder.setCreateTime(now.minusDays(2));
        refundedOrder.setPayTime(now.minusDays(2));
        mockOrders.put(refundedOrder.getOrderId(), refundedOrder);
        orders.add(refundedOrder);

        return orders;
    }

    @Override
    public boolean unregisterTerminal() {
        terminalStatus.setOnline(false);
        if (timeoutMonitor != null) {
            timeoutMonitor.stop();
        }
        System.out.println("✅ Mock终端注销成功");
        return true;
    }

    // ==================== 新增退票相关方法 ====================

    @Override
    public RefundResult applyRefund(String orderId, String refundReason) {
        terminalStatus.updateHeartbeat();
        System.out.println("✅ Mock申请退票 - 订单:" + orderId + " 原因:" + refundReason);

        try {
            Order order = mockOrders.get(orderId);
            if (order == null) {
                return new RefundResult(false, "订单不存在");
            }

            if (order.getStatus() != OrderStatus.PAID) {
                return new RefundResult(false, "只有已支付订单可以退票");
            }

            // 查询退票策略
            RefundPolicy policy = queryRefundPolicy(orderId);
            if (!policy.isAllowRefund()) {
                return new RefundResult(false, "该票种不支持退票: " + policy.getDescription());
            }

            // 模拟退票处理时间
            Thread.sleep(500);

            // 更新订单状态
            order.setStatus(OrderStatus.REFUNDED);

            // 恢复库存
            Train train = mockTrains.get(order.getRequest().getTrainId());
            if (train != null) {
                String seatType = order.getRequest().getSeatType();
                Integer current = train.getSeatInventory().get(seatType);
                if (current != null) {
                    train.getSeatInventory().put(seatType, current + order.getRequest().getPassengerCount());
                }
            }

            // 计算退款金额
            double serviceFee = policy.calculateServiceFee(order.getTotalAmount());
            double refundAmount = policy.calculateRefundAmount(order.getTotalAmount());

            String refundId = "REFUND_" + System.currentTimeMillis();

            RefundResult result = new RefundResult(true, "退票成功", refundId, refundAmount, serviceFee, order.getTotalAmount());
            result.setOrderId(orderId);
            return result;

        } catch (Exception e) {
            return new RefundResult(false, "退票处理异常: " + e.getMessage());
        }
    }

    @Override
    public RefundPolicy queryRefundPolicy(String orderId) {
        terminalStatus.updateHeartbeat();

        Order order = mockOrders.get(orderId);
        if (order == null) {
            return refundPolicies.get("DEFAULT");
        }

        String policyKey = order.getRequest().getTrainId() + "_" + order.getRequest().getSeatType();
        RefundPolicy policy = refundPolicies.get(policyKey);

        if (policy == null) {
            policy = refundPolicies.get("DEFAULT");
        }

        return policy;
    }

    @Override
    public List<Order> getRefundableOrders() {
        terminalStatus.updateHeartbeat();

        List<Order> refundableOrders = new ArrayList<>();
        for (Order order : mockOrders.values()) {
            if (order.getStatus() == OrderStatus.PAID) {
                refundableOrders.add(order);
            }
        }
        System.out.println("✅ Mock查询可退票订单成功，数量: " + refundableOrders.size());
        return refundableOrders;
    }

    @Override
    public boolean cancelRefund(String refundId) {
        terminalStatus.updateHeartbeat();
        System.out.println("✅ Mock取消退票申请 - 退款ID:" + refundId);
        // 简化实现，直接返回成功
        return true;
    }

//    @Override
//    public long getRemainingPaymentTime(String orderId) {
//        Order order = mockOrders.get(orderId);
//        if (order != null && order.getStatus() == OrderStatus.PENDING_PAYMENT) {
//            return order.getRemainingPaymentSeconds();
//        }
//        return 0;
//    }
//
//    @Override
//    public int getMonitoringOrderCount() {
//        return timeoutMonitor != null ? timeoutMonitor.getMonitoringCount() : 0;
//    }

    // ==================== 辅助方法 ====================

    private double calculateOrderAmount(PurchaseRequest request) {
        Train train = mockTrains.get(request.getTrainId());
        if (train == null) {
            return request.getPassengerCount() * 100.0; // 默认价格
        }

        double basePrice = train.getBasePrice();
        // 根据席位类型调整价格
        if ("一等座".equals(request.getSeatType())) {
            basePrice *= 1.5;
        } else if ("商务座".equals(request.getSeatType())) {
            basePrice *= 3.0;
        }

        return basePrice * request.getPassengerCount();
    }

    // ==================== 超时监控内部类 ====================

    private class OrderTimeoutMonitor {
        private final Map<String, Order> pendingOrders;
        private final ScheduledExecutorService scheduler;
        private final long checkInterval;

        public OrderTimeoutMonitor(long checkIntervalSeconds) {
            this.pendingOrders = new ConcurrentHashMap<>();
            this.scheduler = Executors.newScheduledThreadPool(1);
            this.checkInterval = checkIntervalSeconds;
        }

        public void start() {
            scheduler.scheduleAtFixedRate(this::checkTimeouts, 0, checkInterval, TimeUnit.SECONDS);
            System.out.println("✅ 订单超时监控服务已启动，检查间隔: " + checkInterval + "秒");
        }

        public void stop() {
            scheduler.shutdown();
            System.out.println("🛑 订单超时监控服务已停止");
        }

        public void addOrder(Order order) {
            if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                pendingOrders.put(order.getOrderId(), order);
                long remaining = order.getRemainingPaymentSeconds();
                System.out.println("📝 监控订单超时: " + order.getOrderId() + " | 剩余时间: " + remaining + "秒");
            }
        }

        public void removeOrder(String orderId) {
            pendingOrders.remove(orderId);
        }

        private void checkTimeouts() {
            try {
                List<String> timeoutOrders = new ArrayList<>();

                for (Order order : pendingOrders.values()) {
                    if (order.processTimeout()) {
                        timeoutOrders.add(order.getOrderId());
                        // 恢复库存
                        Train train = mockTrains.get(order.getRequest().getTrainId());
                        if (train != null) {
                            String seatType = order.getRequest().getSeatType();
                            Integer current = train.getSeatInventory().get(seatType);
                            if (current != null) {
                                train.getSeatInventory().put(seatType, current + order.getRequest().getPassengerCount());
                            }
                        }
                    }
                }

                // 移除已超时的订单
                for (String orderId : timeoutOrders) {
                    pendingOrders.remove(orderId);
                }

            } catch (Exception e) {
                System.err.println("❌ 超时检查异常: " + e.getMessage());
            }
        }

        public int getMonitoringCount() {
            return pendingOrders.size();
        }
    }
}