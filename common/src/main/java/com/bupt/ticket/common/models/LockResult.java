package com.bupt.ticket.common.models;

import java.io.Serializable;

/**
 * 锁票结果模型
 */
public class LockResult implements Serializable {
    private static final long serialVersionUID = 1L;

    private boolean success;             // 是否成功
    private String orderId;              // 订单ID（成功时返回）
    private String message;              // 结果消息
    private int lockDuration;            // 锁定时长（秒）
    private String errorCode;            // 错误码（失败时返回）

    public LockResult() {}

    // 成功构造方法
    public LockResult(boolean success, String orderId, String message, int lockDuration) {
        this.success = success;
        this.orderId = orderId;
        this.message = message;
        this.lockDuration = lockDuration;
    }

    // 失败构造方法
    public LockResult(boolean success, String message, String errorCode) {
        this.success = success;
        this.message = message;
        this.errorCode = errorCode;
    }

    // 快速创建成功结果
    public static LockResult success(String orderId, String message, int lockDuration) {
        return new LockResult(true, orderId, message, lockDuration);
    }

    // 快速创建失败结果
    public static LockResult failure(String message, String errorCode) {
        return new LockResult(false, message, errorCode);
    }

    // Getter和Setter方法
    public boolean isSuccess() { return success; }
    public void setSuccess(boolean success) { this.success = success; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public int getLockDuration() { return lockDuration; }
    public void setLockDuration(int lockDuration) { this.lockDuration = lockDuration; }

    public String getErrorCode() { return errorCode; }
    public void setErrorCode(String errorCode) { this.errorCode = errorCode; }

    @Override
    public String toString() {
        return String.format("LockResult{success=%s, orderId='%s', message='%s'}",
                success, orderId, message);
    }
}