package com.bupt.ticket.core.service;

import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.exception.TicketSystemException;
import java.util.List;
import java.util.Map;

public interface OrderService {
    Order createOrder(String terminalId, PurchaseRequest request) throws TicketSystemException;
    boolean lockSuccess(String orderId) throws TicketSystemException;
    boolean confirmPayment(String orderId, String paymentId) throws TicketSystemException;
    boolean cancelOrder(String orderId, String reason) throws TicketSystemException;
    boolean timeoutOrder(String orderId) throws TicketSystemException;

    Order getOrderById(String orderId);
    List<Order> getOrdersByTerminal(String terminalId);
    List<Order> getOrdersByTrain(String trainId);
    List<Order> getOrdersByStatus(OrderStatus status);
    List<Order> getExpiredOrders();
    List<Order> getRefundableOrders(String terminalId);

    // 【新增】处理退票业务
    RefundResult processRefund(String orderId);

    Map<String, Object> getOrderStatistics();
    String getServiceStatus();
}