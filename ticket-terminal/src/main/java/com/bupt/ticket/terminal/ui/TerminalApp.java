package com.bupt.ticket.terminal.ui;

import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.terminal.api.TerminalServiceProxy;
import javafx.application.Application;
import javafx.stage.Stage;

/**
 * JavaFX应用程序主类 - 重构版本
 * 使用代理工厂获取服务实例，实现依赖解耦
 */
public class TerminalApp extends Application {

    private TerminalService terminalService;
    private TerminalFXUI terminalUI;

    @Override
    public void init() throws Exception {
        super.init();
        System.out.println("🔧 初始化终端服务...");

        // 🔧 重构：使用代理工厂获取服务实例
        terminalService = TerminalServiceProxy.getInstance();

        // 🔧 新增：服务健康检查
        if (!TerminalServiceProxy.isHealthy()) {
            System.err.println("⚠️ 终端服务健康检查失败，尝试重新初始化...");
            TerminalServiceProxy.forceReconnect();
        }

        System.out.println("✅ 终端服务初始化完成");
        System.out.println("🎯 当前服务模式: " + TerminalServiceProxy.getServiceInfo());
    }

    @Override
    public void start(Stage primaryStage) throws Exception {
        System.out.println("🎨 启动用户界面...");

        // 🔧 重构：UI层不再直接依赖具体服务实现，而是通过代理工厂
        terminalUI = new TerminalFXUI();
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

        // 🔧 重构：使用代理工厂的统一关闭方法
        TerminalServiceProxy.shutdown();

        System.out.println("✅ 应用程序清理完成");
        super.stop();
    }

    /**
     * 🔧 新增：主方法，添加关闭钩子
     */
    public static void main(String[] args) {
        // 添加关闭钩子，确保应用程序退出时资源正确释放
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("🔌 执行关闭钩子，清理资源...");
            TerminalServiceProxy.shutdown();
        }));

        // 启动JavaFX应用
        launch(args);
    }
}