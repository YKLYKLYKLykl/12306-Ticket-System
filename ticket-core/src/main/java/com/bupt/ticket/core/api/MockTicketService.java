package com.bupt.ticket.core.api;

import com.bupt.ticket.core.service.TicketService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.*;
import com.bupt.ticket.common.exception.TicketSystemException;
import com.bupt.ticket.core.socket.ClientHandler;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 票务服务Mock实现 - 用于独立测试和开发
 */
public class MockTicketService implements TicketService {
    private final Map<String, Train> trains = new ConcurrentHashMap<>();
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final Map<String, LockResult> activeLocks = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    private static final int LOCK_DURATION = 60; // 1分钟锁定时长

    public MockTicketService() {
        // 初始化一些测试车次
        initializeTestData();

        // 启动锁超时检查任务
        scheduler.scheduleAtFixedRate(this::checkLockTimeouts, 10, 10, TimeUnit.SECONDS);
    }

    private void initializeTestData() {
        Train train1 = new Train();
        train1.setTrainId("G101");
        train1.setTrainName("北京南-上海虹桥");
        train1.setSeatInventory(new HashMap<>() {{
            put("一等座", 50);
            put("二等座", 200);
        }});
        trains.put("G101", train1);

        Train train2 = new Train();
        train2.setTrainId("G202");
        train2.setTrainName("北京西-广州南");
        train2.setSeatInventory(new HashMap<>() {{
            put("一等座", 30);
            put("二等座", 150);
            put("商务座", 10);
        }});
        trains.put("G202", train2);
    }

    @Override
    public void addOrUpdateTrain(Train train) throws TicketSystemException {
        if (train == null || train.getTrainId() == null) {
            throw ErrorCode.INVALID_TRAIN_ID.toException();
        }
        trains.put(train.getTrainId(), train);
    }

    @Override
    public Train getTrainInventory(String trainId) throws TicketSystemException {
        Train train = trains.get(trainId);
        if (train == null) {
            throw ErrorCode.INVALID_TRAIN_ID.toException();
        }
        return train;
    }

    @Override
    public List<Train> getAllTrains() throws TicketSystemException {
        return new ArrayList<>(trains.values());
    }

    @Override
    public boolean hasAvailableSeats(String trainId, String seatType, int count) throws TicketSystemException {
        Train train = trains.get(trainId);
        if (train == null) {
            throw ErrorCode.INVALID_TRAIN_ID.toException();
        }

        Integer available = train.getSeatInventory().get(seatType);
        if (available == null) {
            throw ErrorCode.INVALID_SEAT_TYPE.toException();
        }

        return available >= count;
    }

    @Override
    public boolean submitPurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        // 验证请求
        if (!request.isValid()) {
            throw ErrorCode.INVALID_PASSENGER_COUNT.toException(request.getValidationError());
        }

        // 检查余票
        if (!hasAvailableSeats(request.getTrainId(), request.getSeatType(), request.getPassengerCount())) {
            throw ErrorCode.TICKET_NOT_AVAILABLE.toException();
        }

        return true;
    }

    @Override
    public LockResult processLockRequest(PurchaseRequest request) throws TicketSystemException {
        // 验证请求
        if (!request.isValid()) {
            return LockResult.failure(request.getValidationError(),
                    String.valueOf(ErrorCode.INVALID_PASSENGER_COUNT.getCode()));
        }

        Train train = trains.get(request.getTrainId());
        if (train == null) {
            return LockResult.failure("车次不存在",
                    String.valueOf(ErrorCode.INVALID_TRAIN_ID.getCode()));
        }

        // 检查余票并锁定
        synchronized (train) {
            Map<String, Integer> inventory = train.getSeatInventory();
            String seatType = request.getSeatType();
            Integer available = inventory.get(seatType);

            if (available == null) {
                return LockResult.failure("无效的席位类型",
                        String.valueOf(ErrorCode.INVALID_SEAT_TYPE.getCode()));
            }

            if (available < request.getPassengerCount()) {
                return LockResult.failure("余票不足",
                        String.valueOf(ErrorCode.TICKET_NOT_AVAILABLE.getCode()));
            }

            // 锁定票务
            inventory.put(seatType, available - request.getPassengerCount());

            // 创建订单
            String orderId = "ORDER_" + System.currentTimeMillis() + "_" + new Random().nextInt(1000);
            Order order = new Order(orderId, request.getTerminalId(), request);
            order.setStatus(OrderStatus.PENDING_PAYMENT);
            orders.put(orderId, order);

            // 记录锁定
            LockResult lockResult = LockResult.success(orderId, "锁票成功", LOCK_DURATION);
            activeLocks.put(orderId, lockResult);

            return lockResult;
        }
    }

    @Override
    public boolean confirmPayment(String orderId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw ErrorCode.ORDER_ALREADY_PAID.toException();
        }

        // 检查锁是否超时
        if (order.isLockExpired()) {
            releaseLock(orderId);
            throw ErrorCode.ORDER_EXPIRED.toException();
        }

        // 更新订单状态
        order.setStatus(OrderStatus.PAID);
        order.setPayTime(java.time.LocalDateTime.now());
        activeLocks.remove(orderId);

        return true;
    }

    @Override
    public boolean cancelOrder(String orderId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }

        if (!order.canBeCancelled()) {
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "订单无法取消");
        }

        // 释放锁定的票务
        releaseLock(orderId);

        // 更新订单状态
        order.setStatus(OrderStatus.CANCELLED);

        return true;
    }

    @Override
    public Order queryOrderStatus(String orderId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }
        return order;
    }

    @Override
    public String getServiceStatus() {
        return String.format("MOCK_SERVICE - Trains: %d, Orders: %d, ActiveLocks: %d",
                trains.size(), orders.size(), activeLocks.size());
    }

    @Override
    public List<ClientHandler> getConnectedClients() {
        return List.of();
    }

    private void releaseLock(String orderId) {
        Order order = orders.get(orderId);
        if (order != null && order.getRequest() != null) {
            PurchaseRequest request = order.getRequest();
            Train train = trains.get(request.getTrainId());

            if (train != null) {
                synchronized (train) {
                    Map<String, Integer> inventory = train.getSeatInventory();
                    String seatType = request.getSeatType();
                    Integer current = inventory.get(seatType);
                    if (current != null) {
                        inventory.put(seatType, current + request.getPassengerCount());
                    }
                }
            }
        }
        activeLocks.remove(orderId);
    }

    private void checkLockTimeouts() {
        List<String> expiredOrders = orders.values().stream()
                .filter(order -> order.getStatus() == OrderStatus.PENDING_PAYMENT && order.isLockExpired())
                .map(Order::getOrderId)
                .collect(Collectors.toList());

        for (String orderId : expiredOrders) {
            Order order = orders.get(orderId);
            if (order != null) {
                order.setStatus(OrderStatus.TIMEOUT);
                releaseLock(orderId);
            }
        }
    }

    public void shutdown() {
        scheduler.shutdown();
    }
}