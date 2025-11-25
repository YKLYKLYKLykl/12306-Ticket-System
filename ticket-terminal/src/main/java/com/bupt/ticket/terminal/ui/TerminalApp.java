package com.bupt.ticket.terminal.ui;

import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.terminal.api.TerminalServiceProxy;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * JavaFX应用程序主类
 */
public class TerminalApp extends Application {

    private TerminalService terminalService;
    private TerminalFXUI terminalUI;

    @Override
    public void init() throws Exception {
        super.init();
        System.out.println("🔧 初始化终端服务...");

        // 初始化终端服务
        terminalService = TerminalServiceProxy.getInstance();

        System.out.println("✅ 终端服务初始化完成");
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        System.out.println("🎨 启动用户界面...");

        // 创建UI实例并启动
        terminalUI = new TerminalFXUI(terminalService);
        terminalUI.start(primaryStage);

        System.out.println("✅ 用户界面启动完成");
    }

    @Override
    public void stop() throws Exception {
        System.out.println("🛑 应用程序正在关闭...");

        // 应用程序关闭时的清理工作
        if (terminalUI != null) {
            terminalUI.cleanup();
        }

        // 注销终端服务
        if (terminalService != null) {
            terminalService.unregisterTerminal();
        }

        System.out.println("✅ 应用程序清理完成");
        super.stop();
    }
}