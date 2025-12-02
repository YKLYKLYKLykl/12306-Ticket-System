package com.bupt.ticket.core.manager;

import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

public class OrderManager {
    private static volatile OrderManager instance;
    public static OrderManager getInstance() {
        if (instance == null) synchronized (OrderManager.class) { if (instance == null) instance = new OrderManager(); }
        return instance;
    }

    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Set<String>> terminalOrders = new ConcurrentHashMap<>();
    private final TicketManager ticketManager = TicketManager.getInstance();
    private final AtomicInteger totalOrders = new AtomicInteger(0);

    private OrderManager() {}

    // 【新增】处理退票
    public RefundResult processRefund(String orderId) {
        Order order = orders.get(orderId);
        if (order == null) return new RefundResult(false, "订单不存在");

        synchronized (order) {
            if (order.getStatus() != OrderStatus.PAID) {
                return new RefundResult(false, "当前状态不可退票: " + order.getStatus());
            }

            // 释放座位
            boolean released = ticketManager.releaseSeatsForRefund(order);

            // 更新状态
            order.setStatus(OrderStatus.REFUNDED);

            RefundResult res = new RefundResult(true, "退票成功");
            res.setRefundId("REF-" + System.currentTimeMillis());
            res.setRefundAmount(order.getTotalAmount() * 0.8);
            System.out.println("✅ 订单退票成功: " + orderId + (released ? " (座位已释放)" : ""));
            return res;
        }
    }

    // 【新增】查询可退票订单
    public List<Order> getRefundableOrders(String terminalId) {
        return orders.values().stream()
                .filter(o -> o.getStatus() == OrderStatus.PAID)
                .filter(o -> terminalId == null || terminalId.equals(o.getTerminalId()))
                .collect(Collectors.toList());
    }

    // 创建订单回调
    public boolean onOrderCreated(Order order) {
        if (order == null) return false;
        orders.put(order.getOrderId(), order);
        terminalOrders.computeIfAbsent(order.getTerminalId(), k->ConcurrentHashMap.newKeySet()).add(order.getOrderId());
        totalOrders.incrementAndGet();
        return true;
    }

    // 状态更新回调
    public boolean onOrderStatusUpdated(String id, OrderStatus oldS, OrderStatus newS) {
        Order o = orders.get(id);
        if (o != null) { o.setStatus(newS); return true; }
        return false;
    }

    // 查询方法
    public Order getOrderById(String id) { return orders.get(id); }
    public List<Order> getOrdersByTerminal(String tid) {
        Set<String> ids = terminalOrders.get(tid);
        if(ids == null) return new ArrayList<>();
        return ids.stream().map(orders::get).filter(Objects::nonNull).collect(Collectors.toList());
    }

    // 占位方法
    public Order createOrder(String t, PurchaseRequest r) { return null; }
    public boolean lockSuccess(String id) { return true; }
    public boolean confirmPayment(String id, String pid) { return ticketManager.confirmPayment(id); }
    public boolean cancelOrder(String id, String r) { return ticketManager.cancelOrder(id); }
    public boolean timeoutOrder(String id) { return ticketManager.releaseExpiredLock(id); }
    public List<Order> getOrdersByTrain(String t) { return new ArrayList<>(); }
    public List<Order> getOrdersByStatus(OrderStatus s) { return new ArrayList<>(); }
    public List<Order> getExpiredOrders() { return new ArrayList<>(); }
    public Map<String, Object> getOrderStatistics() { return new HashMap<>(); }
    public String getManagerStatus() { return "Orders: " + totalOrders.get(); }
}