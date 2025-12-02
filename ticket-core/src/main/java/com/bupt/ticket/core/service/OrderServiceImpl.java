package com.bupt.ticket.core.service;

import com.bupt.ticket.core.manager.OrderManager;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.exception.TicketSystemException;
import java.util.List;
import java.util.Map;

public class OrderServiceImpl implements OrderService {
    private final OrderManager orderManager = OrderManager.getInstance();

    @Override
    public List<Order> getRefundableOrders(String terminalId) {
        return orderManager.getRefundableOrders(terminalId);
    }

    @Override
    public RefundResult processRefund(String orderId) {
        return orderManager.processRefund(orderId);
    }

    // 委托其他方法
    @Override public Order createOrder(String t, PurchaseRequest r) throws TicketSystemException { return orderManager.createOrder(t, r); }
    @Override public boolean lockSuccess(String o) throws TicketSystemException { return orderManager.lockSuccess(o); }
    @Override public boolean confirmPayment(String o, String p) throws TicketSystemException { return orderManager.confirmPayment(o, p); }
    @Override public boolean cancelOrder(String o, String r) throws TicketSystemException { return orderManager.cancelOrder(o, r); }
    @Override public boolean timeoutOrder(String o) throws TicketSystemException { return orderManager.timeoutOrder(o); }
    @Override public Order getOrderById(String o) { return orderManager.getOrderById(o); }
    @Override public List<Order> getOrdersByTerminal(String t) { return orderManager.getOrdersByTerminal(t); }
    @Override public List<Order> getOrdersByTrain(String t) { return orderManager.getOrdersByTrain(t); }
    @Override public List<Order> getOrdersByStatus(OrderStatus s) { return orderManager.getOrdersByStatus(s); }
    @Override public List<Order> getExpiredOrders() { return orderManager.getExpiredOrders(); }
    @Override public Map<String, Object> getOrderStatistics() { return orderManager.getOrderStatistics(); }
    @Override public String getServiceStatus() { return orderManager.getManagerStatus(); }
}