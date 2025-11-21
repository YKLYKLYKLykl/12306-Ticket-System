package com.bupt.ticket.common.constants;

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

    // 系统状态管理
    HEARTBEAT,                 // 心跳检测
    SYSTEM_SHUTDOWN,           // 系统关闭
    TERMINAL_REGISTER,         // 终端注册
    TERMINAL_UNREGISTER,       // 终端注销

    // 错误响应
    ERROR_RESPONSE             // 错误响应
}