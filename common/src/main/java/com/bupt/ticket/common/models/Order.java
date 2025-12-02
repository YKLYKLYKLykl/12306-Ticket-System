package com.bupt.ticket.common.models;

import com.bupt.ticket.common.constants.OrderStatus;
import java.io.Serializable;
import java.time.Duration;
import java.time.LocalDateTime;

/**
 * 订单信息模型 - 包含具体座位信息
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

    // 【新增】具体的座位号信息，例如 "05车12A, 05车12B"
    private String seatLocation;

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
    public String getSeatLocation() { return seatLocation; }
    public void setSeatLocation(String seatLocation) { this.seatLocation = seatLocation; }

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

    private void calculateTotalAmount() {
        if (request != null) {
            this.totalAmount = request.getPassengerCount() * 100.0; // 简化计算
        }
    }

    public boolean isLockExpired() {
        return lockTimeout != null && LocalDateTime.now().isAfter(lockTimeout);
    }

    public boolean canBeCancelled() {
        return status == OrderStatus.PENDING_PAYMENT || status == OrderStatus.REQUESTING;
    }

    public long getRemainingPaymentSeconds() {
        if (lockTimeout == null || status != OrderStatus.PENDING_PAYMENT) {
            return 0;
        }
        Duration duration = Duration.between(LocalDateTime.now(), lockTimeout);
        return Math.max(0, duration.getSeconds());
    }

    public boolean processTimeout() {
        if (isLockExpired() && status == OrderStatus.PENDING_PAYMENT) {
            this.status = OrderStatus.TIMEOUT;
            return true;
        }
        return false;
    }

    public boolean canBeRefunded() { return status == OrderStatus.PAID; }

    public boolean isFinal() {
        return status == OrderStatus.REFUNDED ||
                status == OrderStatus.REFUND_REJECTED ||
                status == OrderStatus.TIMEOUT ||
                status == OrderStatus.CANCELLED;
    }

    public String getStatusDescription() {
        switch (status) {
            case READY: return "就绪状态";
            case REQUESTING: return "请求中";
            case PENDING_PAYMENT: return "待支付";
            case PAID: return "已支付";
            case CANCELLED: return "已取消";
            case TIMEOUT: return "已超时";
            case REFUNDING: return "退票中";
            case REFUNDED: return "已退票";
            case REFUND_REJECTED: return "退票被拒";
            default: return "未知状态";
        }
    }

    public String getFormattedTimeout() {
        return lockTimeout != null ?
                lockTimeout.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")) : "未设置";
    }

    /**
     * 获取格式化后的座位显示
     */
    public String getFormattedSeatInfo() {
        return seatLocation != null && !seatLocation.isEmpty() ? seatLocation : "正在分配座位...";
    }

    @Override
    public String toString() {
        return String.format("Order{id='%s', status=%s, train='%s', seat='%s'}",
                orderId, status,
                request != null ? request.getTrainId() : "null",
                seatLocation);
    }
}