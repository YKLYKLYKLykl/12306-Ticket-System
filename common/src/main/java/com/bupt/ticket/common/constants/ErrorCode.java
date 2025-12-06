package com.bupt.ticket.common.constants;

import com.bupt.ticket.common.exception.TicketSystemException;
import com.bupt.ticket.common.models.SocketMessage;

/**
 * 错误码枚举 - 统一错误处理
 */
public enum ErrorCode {
    // 参数错误
    INVALID_PASSENGER_COUNT(1001, "购票人数超出1-5人范围"),
    INVALID_TRAIN_ID(1002, "无效的车次ID"),
    INVALID_SEAT_TYPE(1003, "无效的席位类型"),
    INVALID_PARAMETER(1004, "无效的终端ID"),

    // 业务逻辑错误
    TICKET_NOT_AVAILABLE(2001, "余票不足"),
    LOCK_TIMEOUT(2002, "锁票超时"),
    ORDER_NOT_FOUND(2003, "订单不存在"),
    ORDER_ALREADY_PAID(2004, "订单已支付"),
    ORDER_EXPIRED(2005, "订单已过期"),

    // ==================== 【新增】往返票相关错误码 ====================
    ROUND_TRIP_NOT_ENABLED(2012, "往返票功能未启用"),
    RETURN_TRAIN_NOT_FOUND(2013, "返程车次不存在"),
    RETURN_TICKET_NOT_AVAILABLE(2014, "返程车票不足"),
    ROUND_TRIP_LOCK_FAILED(2015, "往返票锁定失败"),

    // 改签相关错误码 (保持原样)
    CHANGE_NOT_ALLOWED(2006, "订单不允许改签"),
    CHANGE_TIME_EXPIRED(2007, "改签时间已过"),
    TARGET_TRAIN_FULL(2008, "目标车次已满座"),
    SAME_TRAIN_CHANGE(2009, "不能改签到同一车次"),
    CHANGE_SEAT_UNAVAILABLE(2010, "目标车次座位不足"),
    ORIGINAL_TICKET_RELEASED(2011, "原车票释放失败"),

    // 系统错误
    SYSTEM_ERROR(3001, "系统内部错误"),
    NETWORK_ERROR(3002, "网络通信错误"),
    DATABASE_ERROR(3003, "数据存储错误"),

    // 权限错误
    UNAUTHORIZED_ACCESS(4001, "未授权访问"),
    TERMINAL_NOT_REGISTERED(4002, "终端未注册");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    public static ErrorCode fromCode(int code) {
        for (ErrorCode errorCode : values()) {
            if (errorCode.code == code) {
                return errorCode;
            }
        }
        return SYSTEM_ERROR;
    }

    /**
     * 根据异常创建错误响应消息
     */
    public SocketMessage createErrorResponse(SocketMessage originalMessage) {
        SocketMessage errorResponse = new SocketMessage(
                MessageType.ERROR_RESPONSE,
                this.getMessage()
        );
        errorResponse.setRequestId(originalMessage.getRequestId());
        errorResponse.setSource(originalMessage.getDestination());
        errorResponse.setDestination(originalMessage.getSource());
        return errorResponse;
    }

    /**
     * 快速创建异常实例
     */
    public TicketSystemException toException() {
        return new TicketSystemException(this);
    }

    public TicketSystemException toException(String detailedMessage) {
        return new TicketSystemException(this, detailedMessage);
    }
}