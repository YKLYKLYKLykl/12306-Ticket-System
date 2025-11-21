package com.bupt.ticket.common.exception;

import com.bupt.ticket.common.constants.ErrorCode;

/**
 * 票务系统统一异常类
 * 用于在整个系统中传递业务错误信息
 */
public class TicketSystemException extends RuntimeException {
    private final ErrorCode errorCode;

    public TicketSystemException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public TicketSystemException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public TicketSystemException(ErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public ErrorCode getErrorCode() {
        return errorCode;
    }

    @Override
    public String toString() {
        return String.format("TicketSystemException{errorCode=%s, message='%s'}",
                errorCode, getMessage());
    }
}