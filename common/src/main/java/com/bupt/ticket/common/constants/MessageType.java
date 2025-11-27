package com.bupt.ticket.common.constants;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Socket消息类型枚举 - 定义所有进程间通信的消息类型
 */
public enum MessageType {
    // 票源系统 → 票务系统
    SYNC_TRAIN_INFO,           // 同步车次信息
    ADD_NEW_TRAIN,             // 新增车次
    QUERY_TRAIN_INVENTORY,     // 查询车次库存

    // 购票终端 ↔ 票务系统
    QUERY_TRAIN_LIST,          // 查询车次列表
    LOCK_TICKET_REQUEST,       // 锁票请求
    LOCK_TICKET_RESPONSE,      // 锁票响应
    CONFIRM_PURCHASE,          // 确认购票
    CANCEL_ORDER,              // 取消订单
    QUERY_ORDER_STATUS,        // 查询订单状态
    REFRESH_TICKET_INFO,       // 刷新票务信息

    // ==================== 新增退票相关消息类型 ====================
    REFUND_REQUEST,            // 退票申请
    QUERY_REFUND_POLICY,       // 查询退票策略
    QUERY_REFUNDABLE_ORDERS,   // 查询可退票订单
    CANCEL_REFUND,             // 取消退票申请
    REFUND_RESPONSE,           // 退票响应

    // ==================== 新增订单查询相关消息类型 ====================
    QUERY_ORDERS_BY_TERMINAL,  // 查询终端所有订单

    // 系统状态管理
    HEARTBEAT,                 // 心跳检测
    SYSTEM_SHUTDOWN,           // 系统关闭
    TERMINAL_REGISTER,         // 终端注册
    TERMINAL_UNREGISTER,       // 终端注销

    // ==================== 新增票源系统注册类型 ====================
    SOURCE_REGISTER,           // 票源系统注册
    SOURCE_UNREGISTER,         // 票源系统注销

    QUERY_TRAINS_BY_DATE,      // 按日期查询车次
    ERROR_RESPONSE;            // 错误响应

    @JsonValue
    public String toValue() {
        return this.name();
    }

    @JsonCreator
    public static MessageType fromValue(String value) {
        if (value == null) {
            return null;
        }
        try {
            return MessageType.valueOf(value);
        } catch (IllegalArgumentException e) {
            // 处理未知的消息类型
            System.err.println("未知的消息类型: " + value);
            return null;
        }
    }
}