package com.bupt.ticket.common.constants;

/**
 * 演示模式枚举
 * 用于控制服务器执行不同的并发逻辑
 */
public enum TestMode {
    NORMAL,             // 正常模式 (加锁，安全)
    UNSAFE_OVERSOLD,    // 演示超售 (无锁，Count不一致)
    UNSAFE_CONFLICT,    // 演示座位冲突 (Check-Then-Act非原子，座位号重复)
    DEADLOCK            // 演示死锁 (循环等待)
}