package com.bupt.ticket.common.models;

import com.bupt.ticket.common.constants.OrderStatus;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.Duration;

/**
 * 终端状态信息模型 - 对应PDF中的监控要求
 */
public class TerminalStatus implements Serializable {
    private static final long serialVersionUID = 1L;

    private String terminalId;           // 终端ID
    private String terminalType;         // 终端类型（APP/自助机/窗口）
    private boolean isOnline;            // 是否在线
    private LocalDateTime lastHeartbeat; // 最后心跳时间
    private OrderStatus currentOrderState; // 当前订单状态
    private String currentOrderId;       // 当前订单ID
    private int processedOrders;         // 已处理订单数
    private LocalDateTime startTime;     // 启动时间

    public TerminalStatus() {
        this.startTime = LocalDateTime.now();
        this.isOnline = true;
    }

    public TerminalStatus(String terminalId, String terminalType) {
        this();
        this.terminalId = terminalId;
        this.terminalType = terminalType;
    }

    // Getter和Setter方法
    public String getTerminalId() { return terminalId; }
    public void setTerminalId(String terminalId) { this.terminalId = terminalId; }

    public String getTerminalType() { return terminalType; }
    public void setTerminalType(String terminalType) { this.terminalType = terminalType; }

    public boolean isOnline() { return isOnline; }
    public void setOnline(boolean online) { isOnline = online; }

    public LocalDateTime getLastHeartbeat() { return lastHeartbeat; }
    public void setLastHeartbeat(LocalDateTime lastHeartbeat) {
        this.lastHeartbeat = lastHeartbeat;
    }

    public OrderStatus getCurrentOrderState() { return currentOrderState; }
    public void setCurrentOrderState(OrderStatus currentOrderState) {
        this.currentOrderState = currentOrderState;
    }

    public String getCurrentOrderId() { return currentOrderId; }
    public void setCurrentOrderId(String currentOrderId) {
        this.currentOrderId = currentOrderId;
    }

    public int getProcessedOrders() { return processedOrders; }
    public void setProcessedOrders(int processedOrders) {
        this.processedOrders = processedOrders;
    }

    public LocalDateTime getStartTime() { return startTime; }
    public void setStartTime(LocalDateTime startTime) { this.startTime = startTime; }

    // 业务方法
    public void updateHeartbeat() {
        this.lastHeartbeat = LocalDateTime.now();
        this.isOnline = true;
    }

    public void incrementProcessedOrders() {
        this.processedOrders++;
    }

    public boolean isHeartbeatTimeout() {
        if (lastHeartbeat == null) return true;
        return LocalDateTime.now().minusSeconds(60).isAfter(lastHeartbeat);
    }







    /**
     * 开始处理新订单
     */
    public void startNewOrder(String orderId) {
        this.currentOrderId = orderId;
        this.currentOrderState = OrderStatus.REQUESTING;
    }

    /**
     * 更新订单状态
     */
    public void updateOrderState(OrderStatus newState) {
        this.currentOrderState = newState;
        if (newState == OrderStatus.PAID || newState == OrderStatus.CANCELLED || newState == OrderStatus.TIMEOUT) {
            this.incrementProcessedOrders();
            this.currentOrderId = null;    // 订单完成，清空当前订单
            this.currentOrderState = null;
        }
    }

    /**
     * 获取终端运行时长（分钟）
     */
    public long getUptimeMinutes() {
        if (startTime == null) return 0;
        return Duration.between(startTime, LocalDateTime.now()).toMinutes();
    }

    @Override
    public String toString() {
        return String.format("TerminalStatus{id='%s', type='%s', online=%s, processed=%d, uptime=%dmin}",
                terminalId, terminalType, isOnline, processedOrders, getUptimeMinutes());
    }
}