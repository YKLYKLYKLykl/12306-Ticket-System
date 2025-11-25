// RefundResult.java
package com.bupt.ticket.common.models;

/**
 * 退票结果模型
 */
public class RefundResult {
    private boolean success;
    private String message;
    private String refundId;
    private double refundAmount;
    private double serviceFee;
    private double originalAmount;
    private String refundTime;
    private String orderId;

    // 构造函数
    public RefundResult() {}

    public RefundResult(boolean success, String message) {
        this.success = success;
        this.message = message;
    }

    public RefundResult(boolean success, String message, String refundId,
                        double refundAmount, double serviceFee, double originalAmount) {
        this.success = success;
        this.message = message;
        this.refundId = refundId;
        this.refundAmount = refundAmount;
        this.serviceFee = serviceFee;
        this.originalAmount = originalAmount;
        this.refundTime = java.time.LocalDateTime.now().toString();
    }

    // Getter和Setter
    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public String getRefundId() { return refundId; }
    public void setRefundId(String refundId) { this.refundId = refundId; }

    public double getRefundAmount() { return refundAmount; }
    public void setRefundAmount(double refundAmount) { this.refundAmount = refundAmount; }

    public double getServiceFee() { return serviceFee; }
    public void setServiceFee(double serviceFee) { this.serviceFee = serviceFee; }

    public double getOriginalAmount() { return originalAmount; }
    public void setOriginalAmount(double originalAmount) { this.originalAmount = originalAmount; }

    public String getRefundTime() { return refundTime; }
    public void setRefundTime(String refundTime) { this.refundTime = refundTime; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
}