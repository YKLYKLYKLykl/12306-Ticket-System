package com.bupt.ticket.core.api;

import com.bupt.ticket.core.service.OrderService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.*;
import com.bupt.ticket.common.exception.TicketSystemException;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 订单服务Mock实现 - 用于独立测试和开发
 */
public class MockOrderService implements OrderService {
    private final Map<String, Order> orders = new ConcurrentHashMap<>();
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

    private static final int LOCK_TIMEOUT_MINUTES = 1;

    public MockOrderService() {
        // 启动订单超时检查任务
        scheduler.scheduleAtFixedRate(this::checkOrderTimeouts, 1, 1, TimeUnit.MINUTES);
    }

    @Override
    public Order createOrder(String terminalId, PurchaseRequest request) throws TicketSystemException {
        if (!request.isValid()) {
            throw ErrorCode.INVALID_PASSENGER_COUNT.toException(request.getValidationError());
        }

        String orderId = generateOrderId();
        Order order = new Order(orderId, terminalId, request);
        order.setStatus(OrderStatus.REQUESTING);
        order.setLockTimeout(LocalDateTime.now().plusMinutes(LOCK_TIMEOUT_MINUTES));

        orders.put(orderId, order);
        return order;
    }

    @Override
    public boolean lockSuccess(String orderId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }

        if (order.getStatus() != OrderStatus.REQUESTING) {
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR,
                    "订单状态不正确，无法锁定: " + order.getStatus());
        }

        order.setStatus(OrderStatus.PENDING_PAYMENT);
        return true;
    }

    @Override
    public boolean confirmPayment(String orderId, String paymentId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw ErrorCode.ORDER_ALREADY_PAID.toException();
        }

        if (order.isLockExpired()) {
            order.setStatus(OrderStatus.TIMEOUT);
            throw ErrorCode.ORDER_EXPIRED.toException();
        }

        order.setStatus(OrderStatus.PAID);
        order.setPaymentId(paymentId);
        order.setPayTime(LocalDateTime.now());

        return true;
    }

    @Override
    public boolean cancelOrder(String orderId, String reason) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }

        if (!order.canBeCancelled()) {
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR,
                    "订单无法取消，当前状态: " + order.getStatus());
        }

        order.setStatus(OrderStatus.CANCELLED);
        return true;
    }

    @Override
    public boolean timeoutOrder(String orderId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }

        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            order.setStatus(OrderStatus.TIMEOUT);
            return true;
        }

        return false;
    }

    @Override
    public Order getOrderById(String orderId) throws TicketSystemException {
        Order order = orders.get(orderId);
        if (order == null) {
            throw ErrorCode.ORDER_NOT_FOUND.toException();
        }
        return order;
    }

    @Override
    public List<Order> getOrdersByTerminal(String terminalId) throws TicketSystemException {
        return orders.values().stream()
                .filter(order -> terminalId.equals(order.getTerminalId()))
                .collect(Collectors.toList());
    }

    @Override
    public List<Order> getOrdersByTrain(String trainId) throws TicketSystemException {
        return orders.values().stream()
                .filter(order -> order.getRequest() != null && trainId.equals(order.getRequest().getTrainId()))
                .collect(Collectors.toList());
    }

    @Override
    public List<Order> getOrdersByStatus(OrderStatus status) throws TicketSystemException {
        return orders.values().stream()
                .filter(order -> status == order.getStatus())
                .collect(Collectors.toList());
    }

    @Override
    public List<Order> getExpiredOrders() throws TicketSystemException {
        return getOrdersByStatus(OrderStatus.TIMEOUT);
    }

    @Override
    public Map<String, Object> getOrderStatistics() throws TicketSystemException {
        Map<String, Object> stats = new HashMap<>();

        stats.put("totalOrders", orders.size());
        stats.put("byStatus", orders.values().stream()
                .collect(Collectors.groupingBy(Order::getStatus, Collectors.counting())));
        stats.put("byTerminal", orders.values().stream()
                .collect(Collectors.groupingBy(Order::getTerminalId, Collectors.counting())));
        stats.put("recentOrders", orders.values().stream()
                .sorted((o1, o2) -> o2.getCreateTime().compareTo(o1.getCreateTime()))
                .limit(10)
                .collect(Collectors.toList()));

        return stats;
    }

    @Override
    public String getServiceStatus() {
        return String.format("MOCK_ORDER_SERVICE - Total Orders: %d, Active: %d",
                orders.size(),
                getOrdersByStatus(OrderStatus.PENDING_PAYMENT).size());
    }

    private String generateOrderId() {
        return "MOCK_ORDER_" + System.currentTimeMillis() + "_" +
                String.format("%04d", new Random().nextInt(10000));
    }

    private void checkOrderTimeouts() {
        LocalDateTime now = LocalDateTime.now();
        orders.values().stream()
                .filter(order -> order.getStatus() == OrderStatus.PENDING_PAYMENT)
                .filter(order -> order.getLockTimeout() != null && order.getLockTimeout().isBefore(now))
                .forEach(order -> {
                    order.setStatus(OrderStatus.TIMEOUT);
                    System.out.println("订单超时自动取消: " + order.getOrderId());
                });
    }

    public void shutdown() {
        scheduler.shutdown();
    }

    // 测试辅助方法
    public void clearAllOrders() {
        orders.clear();
    }

    public int getOrderCount() {
        return orders.size();
    }
}