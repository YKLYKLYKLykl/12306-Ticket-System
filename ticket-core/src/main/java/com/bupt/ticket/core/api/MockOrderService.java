package com.bupt.ticket.core.api;

import com.bupt.ticket.core.service.OrderService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.*;
import com.bupt.ticket.common.exception.TicketSystemException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 订单服务Mock实现 - 修复版 (包含 processRefund)
 */
public class MockOrderService implements OrderService {

    @Override
    public Order createOrder(String terminalId, PurchaseRequest request) throws TicketSystemException {
        return new Order("MOCK_" + System.currentTimeMillis(), terminalId, request);
    }

    @Override
    public boolean lockSuccess(String orderId) throws TicketSystemException {
        return true;
    }

    @Override
    public boolean confirmPayment(String orderId, String paymentId) throws TicketSystemException {
        return true;
    }

    @Override
    public boolean cancelOrder(String orderId, String reason) throws TicketSystemException {
        return true;
    }

    @Override
    public boolean timeoutOrder(String orderId) throws TicketSystemException {
        return true;
    }

    @Override
    public Order getOrderById(String orderId) {
        Order o = new Order();
        o.setOrderId(orderId);
        o.setStatus(OrderStatus.PAID);
        return o;
    }

    @Override
    public List<Order> getOrdersByTerminal(String terminalId) {
        return new ArrayList<>();
    }

    @Override
    public List<Order> getOrdersByTrain(String trainId) {
        return new ArrayList<>();
    }

    @Override
    public List<Order> getOrdersByStatus(OrderStatus status) {
        return new ArrayList<>();
    }

    @Override
    public List<Order> getExpiredOrders() {
        return new ArrayList<>();
    }

    @Override
    public List<Order> getRefundableOrders(String terminalId) {
        return new ArrayList<>();
    }

    // 【新增】实现缺失的方法
    @Override
    public RefundResult processRefund(String orderId) {
        RefundResult result = new RefundResult(true, "Mock退票成功");
        result.setRefundId("MOCK_REF_" + System.currentTimeMillis());
        result.setRefundAmount(100.0);
        return result;
    }

    @Override
    public Map<String, Object> getOrderStatistics() {
        return new HashMap<>();
    }

    @Override
    public String getServiceStatus() {
        return "MOCK_ACTIVE";
    }
}