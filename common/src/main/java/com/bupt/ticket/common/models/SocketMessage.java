package com.bupt.ticket.common.models;

import com.bupt.ticket.common.constants.MessageType;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.io.Serializable;

/**
 * Socket消息格式 - 统一的进程间通信消息格式
 */
public class SocketMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    private MessageType type;            // 消息类型
    private String requestId;            // 请求ID（用于匹配请求响应）
    private long timestamp;              // 时间戳
    private Object data;                 // 消息数据
    private String source;               // 消息来源
    private String destination;          // 消息目标

    public SocketMessage() {
        this.timestamp = System.currentTimeMillis();
        this.requestId = java.util.UUID.randomUUID().toString();
    }

    public SocketMessage(MessageType type, Object data) {
        this();
        this.type = type;
        this.data = data;
        // 设置默认的source和destination
        this.source = "unknown";
        this.destination = "unknown";
    }

    public SocketMessage(MessageType type, Object data, String source, String destination) {
        this(type, data);
        this.source = source != null ? source : "unknown";
        this.destination = destination != null ? destination : "unknown";
    }

    // Getter和Setter方法
    public MessageType getType() { return type; }
    public void setType(MessageType type) { this.type = type; }

    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public Object getData() { return data; }
    public void setData(Object data) { this.data = data; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }

    // 工具方法
    @JsonIgnore
    public boolean isHeartbeat() {
        return type == MessageType.HEARTBEAT;
    }

    @JsonIgnore
    public boolean isError() {
        return type == MessageType.ERROR_RESPONSE;
    }

    // 快速创建响应消息
    public SocketMessage createResponse(Object responseData) {
        SocketMessage response = new SocketMessage(this.type, responseData);
        response.setRequestId(this.requestId);
        response.setSource(this.destination);
        response.setDestination(this.source);

        // 添加调试信息
        System.out.println("🔧 创建响应: " + this.type + " -> " + response.getType() +
                " [源: " + response.getSource() + " -> 目标: " + response.getDestination() + "]");

        return response;
    }

    // 快速创建错误响应
    public SocketMessage createErrorResponse(String errorMessage) {
        SocketMessage error = new SocketMessage(MessageType.ERROR_RESPONSE, errorMessage);
        error.setRequestId(this.requestId);
        error.setSource(this.destination);
        error.setDestination(this.source);
        return error;
    }

    @Override
    public String toString() {
        return String.format("SocketMessage{type=%s, source='%s', destination='%s', requestId='%s', timestamp=%d}",
                type, source, destination, requestId, timestamp);
    }
}