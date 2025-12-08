package com.bupt.ticket.terminal;

import com.bupt.ticket.terminal.config.TerminalConfig;
import com.bupt.ticket.terminal.ui.TerminalFXUI;
import javafx.application.Application;

/**
 * 购票终端系统主入口
 */
public class TicketTerminal {

    public static void main(String[] args) {
        try {
            // 1. 处理命令行参数
            processCommandLineArgs(args);

            // 2. 验证配置
            if (!TerminalConfig.validateConfig()) {
                System.err.println("❌ 终端配置无效，请检查配置！");
                return;
            }

            // 3. 打印启动信息
            printStartupInfo();

            // 4. 启动JavaFX应用程序
            System.out.println("🚀 启动JavaFX用户界面...");
            Application.launch(TerminalFXUI.class, args);

        } catch (Exception e) {
            System.err.println("❌ 终端系统启动失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void processCommandLineArgs(String[] args) {
        if (args.length > 0) {
            System.out.println("🔧 正在解析命令行参数...");
            for (String arg : args) {
                // 支持格式: --terminalType=MOBILE_APP
                if (arg.startsWith("--terminalType=")) {
                    String typeStr = arg.substring("--terminalType=".length());
                    setType(typeStr);
                }
                // 支持格式: --terminalId=MY_ID
                else if (arg.startsWith("--terminalId=")) {
                    String id = arg.substring("--terminalId=".length());
                    TerminalConfig.setTerminalId(id);
                }
                // 支持简写格式: MOBILE_APP 或 SELF_SERVICE
                else if (!arg.startsWith("-")) {
                    setType(arg);
                }
            }
        }
    }

    private static void setType(String typeStr) {
        try {
            TerminalConfig.TerminalType type = TerminalConfig.TerminalType.valueOf(typeStr.toUpperCase());
            TerminalConfig.setTerminalType(type);
            System.out.println("✅ 已设置终端类型为: " + type.getDescription());
        } catch (IllegalArgumentException e) {
            System.err.println("⚠️ 未知的终端类型: " + typeStr + " (将使用默认值)");
        }
    }

    private static void printStartupInfo() {
        System.out.println("\n" +
                "╔══════════════════════════════════════════╗\n" +
                "║          购票终端系统启动               ║\n" +
                "║         Ticket Terminal System          ║\n" +
                "╚══════════════════════════════════════════╝\n");
        System.out.println("终端ID: " + TerminalConfig.getDynamicTerminalId());
        System.out.println("终端类型: " + TerminalConfig.getTerminalType().getDescription());
        System.out.println("运行模式: " + TerminalConfig.getRunModeDescription());
        System.out.println("核心服务器: " + TerminalConfig.getCoreServerHost() + ":" + TerminalConfig.getCoreServerPort());
        System.out.println("==========================================\n");
    }

}