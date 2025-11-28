package com.bupt.ticket.terminal.test;

import com.bupt.ticket.terminal.TicketTerminalSystem;

public class MainClassTest {
    public static void main(String[] args) {
        System.out.println("=== 主类直接执行测试 ===");
        System.out.println("开始时间: " + java.time.LocalDateTime.now());
        System.out.println();

        // 设置Mock模式
        System.setProperty("ticket.run.mode", "SINGLE_MACHINE");

        System.out.println("🚀 准备执行 TicketTerminal.main()...");
        System.out.println("   运行模式: " + System.getProperty("ticket.run.mode"));
        System.out.println();

        try {
            // 直接调用TicketTerminal的main方法
            TicketTerminalSystem.main(args);

            System.out.println();
            System.out.println("✅ 主类执行完成（如果没有异常退出）");

        } catch (Exception e) {
            System.out.println();
            System.out.println("❌ 主类执行失败: " + e.getMessage());
            e.printStackTrace();

        }
    }
}