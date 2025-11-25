// RefundPolicy.java
package com.bupt.ticket.common.models;

/**
 * 退票策略模型
 */
public class RefundPolicy {
    private boolean allowRefund;
    private String deadline;           // 退票截止时间
    private double serviceFeeRate;     // 手续费比例
    private String description;        // 退票规则描述
    private String trainId;            // 车次ID
    private String seatType;           // 席位类型

    public RefundPolicy() {}

    public RefundPolicy(boolean allowRefund, String deadline, double serviceFeeRate, String description) {
        this.allowRefund = allowRefund;
        this.deadline = deadline;
        this.serviceFeeRate = serviceFeeRate;
        this.description = description;
    }

    // Getter和Setter方法
    public boolean isAllowRefund() { return allowRefund; }
    public void setAllowRefund(boolean allowRefund) { this.allowRefund = allowRefund; }

    public String getDeadline() { return deadline; }
    public void setDeadline(String deadline) { this.deadline = deadline; }

    public double getServiceFeeRate() { return serviceFeeRate; }
    public void setServiceFeeRate(double serviceFeeRate) { this.serviceFeeRate = serviceFeeRate; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getTrainId() { return trainId; }
    public void setTrainId(String trainId) { this.trainId = trainId; }

    public String getSeatType() { return seatType; }
    public void setSeatType(String seatType) { this.seatType = seatType; }

    // 计算实际退款金额
    public double calculateRefundAmount(double originalAmount) {
        return originalAmount * (1 - serviceFeeRate);
    }

    // 计算手续费
    public double calculateServiceFee(double originalAmount) {
        return originalAmount * serviceFeeRate;
    }
}