package com.bupt.ticket.common.models;

import com.bupt.ticket.common.constants.OrderStatus;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单信息模型 - 对应PDF中的订单状态管理要求
 */
public class Order implements Serializable {
    private static final long serialVersionUID = 1L;

    private String orderId;              // 订单ID
    private String terminalId;           // 终端ID
    private PurchaseRequest request;     // 购票请求
    private OrderStatus status;          // 订单状态
    private LocalDateTime createTime;    // 创建时间
    private LocalDateTime lockTimeout;   // 锁票超时时间
    private LocalDateTime payTime;       // 支付时间
    private double totalAmount;          // 订单总金额
    private String paymentId;            // 支付ID

    public Order() {
        this.createTime = LocalDateTime.now();
        this.status = OrderStatus.READY;
    }

    public Order(String orderId, String terminalId, PurchaseRequest request) {
        this();
        this.orderId = orderId;
        this.terminalId = terminalId;
        this.request = request;
        calculateTotalAmount();
    }

    // Getter和Setter方法
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getTerminalId() { return terminalId; }
    public void setTerminalId(String terminalId) { this.terminalId = terminalId; }

    public PurchaseRequest getRequest() { return request; }
    public void setRequest(PurchaseRequest request) {
        this.request = request;
        calculateTotalAmount();
    }

    public OrderStatus getStatus() { return status; }
    public void setStatus(OrderStatus status) { this.status = status; }

    public LocalDateTime getCreateTime() { return createTime; }
    public void setCreateTime(LocalDateTime createTime) { this.createTime = createTime; }

    public LocalDateTime getLockTimeout() { return lockTimeout; }
    public void setLockTimeout(LocalDateTime lockTimeout) { this.lockTimeout = lockTimeout; }

    public LocalDateTime getPayTime() { return payTime; }
    public void setPayTime(LocalDateTime payTime) { this.payTime = payTime; }

    public double getTotalAmount() { return totalAmount; }
    public void setTotalAmount(double totalAmount) { this.totalAmount = totalAmount; }

    public String getPaymentId() { return paymentId; }
    public void setPaymentId(String paymentId) { this.paymentId = paymentId; }

    // 业务方法
    private void calculateTotalAmount() {
        if (request != null) {
            // 简化的金额计算，实际应根据席位类型和票价计算
            this.totalAmount = request.getPassengerCount() * 100.0;
        }
    }

    public boolean isLockExpired() {
        return lockTimeout != null && LocalDateTime.now().isAfter(lockTimeout);
    }

    public boolean canBeCancelled() {
        return status == OrderStatus.PENDING_PAYMENT || status == OrderStatus.REQUESTING;
    }

    @Override
    public String toString() {
        return String.format("Order{id='%s', status=%s, train='%s', passengers=%d}",
                orderId, status,
                request != null ? request.getTrainId() : "null",
                request != null ? request.getPassengerCount() : 0);
    }
}