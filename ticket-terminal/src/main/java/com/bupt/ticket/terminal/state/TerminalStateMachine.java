package com.bupt.ticket.terminal.state;

import com.bupt.ticket.common.models.TerminalStatus;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.terminal.config.TerminalConfig;

/**
 * 终端状态机
 */
public class TerminalStateMachine {
    private TerminalStatus terminalStatus;
    private String currentOrderId;

    public TerminalStateMachine() {
        this.terminalStatus = new TerminalStatus();
        this.terminalStatus.setTerminalId(TerminalConfig.TERMINAL_ID);
        this.terminalStatus.setTerminalType(TerminalConfig.TERMINAL_TYPE.name());
        this.terminalStatus.setOnline(false);
        this.terminalStatus.setStartTime(java.time.LocalDateTime.now());
    }

    public void startNewOrder(String orderId) {
        this.currentOrderId = orderId;
        terminalStatus.startNewOrder(orderId);
    }

    public void updateOrderState(OrderStatus newStatus) {
        terminalStatus.updateOrderState(newStatus);
        if (newStatus == OrderStatus.PAID || newStatus == OrderStatus.CANCELLED) {
            this.currentOrderId = null;
        }
    }

    public void updateHeartbeat() {
        terminalStatus.updateHeartbeat();
    }

    public boolean isHeartbeatTimeout() {
        return terminalStatus.isHeartbeatTimeout();
    }

    public void setOnline(boolean online) {
        terminalStatus.setOnline(online);
    }

    public boolean isOnline() {
        return terminalStatus.isOnline();
    }

    public String getCurrentOrderId() {
        return currentOrderId;
    }

    public TerminalStatus getTerminalStatus() {
        return terminalStatus;
    }
}