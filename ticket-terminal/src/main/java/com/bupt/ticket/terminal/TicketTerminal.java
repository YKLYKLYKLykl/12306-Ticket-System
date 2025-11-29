package com.bupt.ticket.terminal;

import com.bupt.ticket.terminal.config.TerminalConfig;
import com.bupt.ticket.terminal.ui.TerminalApp;
import javafx.application.Application;

/**
 * 购票终端系统主入口 - 进程2
 * 适配JavaFX版本
 */
public class TicketTerminal {

    public static void main(String[] args) {
        try {
            // 🆕 新增：处理命令行参数
            processCommandLineArgs(args);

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

    /**
     * 🆕 处理命令行参数 - 支持多终端运行
     */
    private static void processCommandLineArgs(String[] args) {
        if (args.length > 0) {
            System.out.println("🔧 处理命令行参数...");

            for (String arg : args) {
                if (arg.startsWith("--terminalId=")) {
                    String terminalId = arg.substring("--terminalId=".length());
                    TerminalConfig.DynamicConfig.setCustomTerminalId(terminalId);
                    System.out.println("✅ 设置终端ID: " + terminalId);
                }
                else if (arg.startsWith("--terminalType=")) {
                    String terminalType = arg.substring("--terminalType=".length());
                    try {
                        TerminalConfig.TerminalType type = TerminalConfig.TerminalType.valueOf(terminalType.toUpperCase());
                        TerminalConfig.DynamicConfig.setCustomTerminalType(type);
                        System.out.println("✅ 设置终端类型: " + type);
                    } catch (IllegalArgumentException e) {
                        System.err.println("❌ 无效的终端类型: " + terminalType);
                    }
                }
                else if (arg.equals("--help") || arg.equals("-h")) {
                    printHelp();
                    System.exit(0);
                }
            }
        }
    }

    /**
     * 🆕 打印帮助信息
     */
    private static void printHelp() {
        System.out.println("\n🎫 购票终端系统 - 多终端运行指南");
        System.out.println("==========================================");
        System.out.println("用法: java -jar ticket-terminal.jar [选项]");
        System.out.println();
        System.out.println("选项:");
        System.out.println("  --terminalId=ID      设置终端ID (例如: KIOSK_001)");
        System.out.println("  --terminalType=TYPE  设置终端类型 (MOBILE_APP, SELF_SERVICE, WINDOW, THIRD_PARTY)");
        System.out.println("  --help, -h           显示此帮助信息");
        System.out.println();
        System.out.println("多终端运行示例:");
        System.out.println("  终端1: java -jar terminal.jar --terminalId=KIOSK_001 --terminalType=SELF_SERVICE");
        System.out.println("  终端2: java -jar terminal.jar --terminalId=KIOSK_002 --terminalType=SELF_SERVICE");
        System.out.println("  终端3: java -jar terminal.jar --terminalId=APP_USER_001 --terminalType=MOBILE_APP");
        System.out.println("==========================================\n");
    }

    private static void printStartupInfo() {
        // 🔧 修改：使用动态配置
        String dynamicTerminalId = TerminalConfig.getDynamicTerminalId();
        TerminalConfig.TerminalType dynamicTerminalType = TerminalConfig.getDynamicTerminalType();

        System.out.println("\n" +
                "╔══════════════════════════════════════════╗\n" +
                "║          购票终端系统启动               ║\n" +
                "║         Ticket Terminal System          ║\n" +
                "╚══════════════════════════════════════════╝\n");
        System.out.println("终端ID: " + dynamicTerminalId);
        System.out.println("终端类型: " + dynamicTerminalType.getDescription());
        System.out.println("运行模式: " + TerminalConfig.getRunModeDescription());
        System.out.println("核心服务器: " + TerminalConfig.getCoreServerHost() + ":" + TerminalConfig.getCoreServerPort());
        System.out.println("启动时间: " + java.time.LocalDateTime.now());
        System.out.println("JavaFX版本: " + System.getProperty("javafx.version", "未知"));
        System.out.println("Java版本: " + System.getProperty("java.version"));
        System.out.println("==========================================\n");
    }
}