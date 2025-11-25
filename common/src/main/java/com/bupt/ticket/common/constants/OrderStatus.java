// OrderStatus.java - 扩展退票相关状态
package com.bupt.ticket.common.constants;

/**
 * 订单状态枚举 - 扩展退票功能
 */
public enum OrderStatus {
    READY("就绪状态", 0),              // 初始状态
    REQUESTING("请求中", 1),           // T1: 终端发送锁票请求
    PENDING_PAYMENT("待支付", 2),      // T2: 锁票成功，等待支付
    PAID("已支付", 3),                 // T3: 支付成功
    CANCELLED("已取消", 4),            // T4: 主动取消
    TIMEOUT("已超时", 5),              // T5: 锁票超时
    // 退票相关状态
    REFUNDING("退票中", 6),            // 退票申请已提交
    REFUNDED("已退票", 7),             // 退票完成
    REFUND_REJECTED("退票被拒", 8);    // 退票申请被拒绝

    private final String description;
    private final int code;

    OrderStatus(String description, int code) {
        this.description = description;
        this.code = code;
    }

    public String getDescription() {
        return description;
    }

    public int getCode() {
        return code;
    }

    public static OrderStatus fromCode(int code) {
        for (OrderStatus status : values()) {
            if (status.code == code) {
                return status;
            }
        }
        throw new IllegalArgumentException("未知订单状态码: " + code);
    }

    // 检查订单是否可以取消（未支付状态）
    public boolean canBeCancelled() {
        return this == PENDING_PAYMENT || this == REQUESTING;
    }

    // 检查订单是否可以退票（已支付且在合理时间内）
    public boolean canBeRefunded() {
        return this == PAID;
    }

    // 检查订单是否已完成（不可再操作）
    public boolean isFinal() {
        return this == REFUNDED || this == REFUND_REJECTED || this == TIMEOUT;
    }
}