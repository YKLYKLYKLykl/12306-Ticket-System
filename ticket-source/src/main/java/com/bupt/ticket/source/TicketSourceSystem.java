package com.bupt.ticket.source;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.source.service.SourceService;
import com.bupt.ticket.source.service.SourceServiceImpl;
import com.bupt.ticket.source.socket.SourceServiceSocketAdapter;
import com.bupt.ticket.source.ui.SourceUI;
import javafx.application.Application;

public class TicketSourceSystem {
    private SourceService sourceService;
    private SourceServiceSocketAdapter socketAdapter;
    private static TicketSourceSystem instance;
    private static volatile boolean mainInstanceSet = false; // 🔧 新增：标记主实例


    public static void main(String[] args) {
        System.out.println("=== 票源系统启动 ===");

        // 启动后台服务
        TicketSourceSystem system = new TicketSourceSystem();
        system.start();

        // 🔧 修复：将主实例设置为单例
        instance = system;
        mainInstanceSet = true;
        System.out.println("✅ 主实例已设置为单例");

        // 延迟启动UI，确保Socket连接先建立
        new Thread(() -> {
            try {
                Thread.sleep(5000); // 等待2秒让Socket连接建立
                System.out.println("启动图形界面...");
                Application.launch(SourceUI.class, args);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }

    // 添加getInstance方法
    public static TicketSourceSystem getInstance() {
        if (instance == null) {
            // 🔧 修复：如果主实例还没设置，等待一下
            if (!mainInstanceSet) {
                System.out.println("⚠️ 单例实例尚未设置，等待主实例初始化...");
                int retry = 0;
                while (!mainInstanceSet && retry < 50) { // 最多等待5秒
                    try {
                        Thread.sleep(100);
                        retry++;
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
            // 如果等待后还是null，创建降级实例（不应该发生）
            if (instance == null) {
                System.out.println("❌ 无法获取主实例，创建降级实例");
                instance = new TicketSourceSystem();
                instance.start(); // 启动降级实例
            }
        }
        return instance;
    }

    public void start() {
        System.out.println("运行模式: " + NetworkConfig.getCurrentMode());
        System.out.println("核心服务器: " + NetworkConfig.getCoreServerHost() + ":" + NetworkConfig.getCoreServerPort());

        // 先初始化Socket适配器
        this.socketAdapter = new SourceServiceSocketAdapter();

        // 初始化服务，传入socketAdapter
        this.sourceService = new SourceServiceImpl(socketAdapter);

        // 🔧 修复关键：设置socketAdapter的sourceService引用
        this.socketAdapter.setSourceService(sourceService);

        // 启动Socket适配器
        this.socketAdapter.start();

        // 加载初始数据（内部会尝试同步）
        sourceService.loadInitialData();

        System.out.println("票源系统后台服务启动完成");
    }

    public void shutdown() {
        if (socketAdapter != null) {
            socketAdapter.stop();
        }
        if (sourceService != null) {
            sourceService.saveCurrentData();
        }
        System.out.println("票源系统已关闭");
    }

    public SourceService getSourceService() {
        return sourceService;
    }
}