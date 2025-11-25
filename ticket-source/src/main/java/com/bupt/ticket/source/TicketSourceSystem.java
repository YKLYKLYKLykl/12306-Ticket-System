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

    public static void main(String[] args) {
        System.out.println("=== 票源系统启动 ===");

        // 启动后台服务
        TicketSourceSystem system = new TicketSourceSystem();
        system.start();

        // 启动JavaFX UI
        System.out.println("启动图形界面...");
        Application.launch(SourceUI.class, args);
    }

    // 添加getInstance方法
    public static TicketSourceSystem getInstance() {
        if (instance == null) {
            instance = new TicketSourceSystem();
        }
        return instance;
    }

    public void start() {
        System.out.println("运行模式: " + NetworkConfig.getCurrentMode());
        System.out.println("核心服务器: " + NetworkConfig.getCoreServerHost() + ":" + NetworkConfig.getCoreServerPort());

        // 初始化服务
        this.sourceService = new SourceServiceImpl();

        // 初始化Socket适配器
        this.socketAdapter = new SourceServiceSocketAdapter(sourceService);
        this.socketAdapter.start();

        // 加载初始数据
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