package com.bupt.ticket.common.constants;

/**
 * 订单状态枚举 - 对应PDF中的T1-T5状态转换
 */
public enum OrderStatus {
    READY("就绪状态", 0),              // 初始状态
    REQUESTING("请求中", 1),           // T1: 终端发送锁票请求
    PENDING_PAYMENT("待支付", 2),      // T2: 锁票成功，等待支付
    PAID("已支付", 3),                 // T3: 支付成功
    CANCELLED("已取消", 4),            // T4: 主动取消
    TIMEOUT("已超时", 5);              // T5: 锁票超时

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
}