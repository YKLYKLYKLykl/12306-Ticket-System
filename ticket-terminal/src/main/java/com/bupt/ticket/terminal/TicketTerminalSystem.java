package com.bupt.ticket.terminal;

import com.bupt.ticket.terminal.config.TerminalConfig;
import com.bupt.ticket.terminal.ui.TerminalApp;
import javafx.application.Application;

/**
 * 购票终端系统主入口 - 进程2
 * 适配JavaFX版本
 */
public class TicketTerminalSystem {

    public static void main(String[] args) {
        try {
            // 验证配置
            if (!TerminalConfig.validateConfig()) {
                System.err.println("❌ 终端配置无效，请检查配置！");
                return;
            }

            // 打印启动信息
            printStartupInfo();

            // 启动JavaFX应用程序
            System.out.println("🚀 启动JavaFX用户界面...");
            Application.launch(TerminalApp.class, args);

        } catch (Exception e) {
            System.err.println("❌ 终端系统启动失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void printStartupInfo() {
        System.out.println("\n" +
                "╔══════════════════════════════════════════╗\n" +
                "║          购票终端系统启动               ║\n" +
                "║         Ticket Terminal System          ║\n" +
                "╚══════════════════════════════════════════╝\n");
        System.out.println("终端ID: " + TerminalConfig.TERMINAL_ID);
        System.out.println("终端类型: " + TerminalConfig.TERMINAL_TYPE.getDescription());
        System.out.println("运行模式: " + TerminalConfig.getRunModeDescription());
        System.out.println("核心服务器: " + TerminalConfig.getCoreServerHost() + ":" + TerminalConfig.getCoreServerPort());
        System.out.println("启动时间: " + java.time.LocalDateTime.now());
        System.out.println("JavaFX版本: " + System.getProperty("javafx.version", "未知"));
        System.out.println("Java版本: " + System.getProperty("java.version"));
        System.out.println("==========================================\n");
    }
}