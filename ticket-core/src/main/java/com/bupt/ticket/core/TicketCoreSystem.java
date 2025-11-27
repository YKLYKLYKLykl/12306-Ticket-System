package com.bupt.ticket.core;

import com.bupt.ticket.core.socket.TicketServer;
import com.bupt.ticket.core.socket.TicketServiceSocketAdapter;
import com.bupt.ticket.core.ui.TicketCoreUI;
import javafx.application.Application;

// 在TicketCoreSystem中测试
public class TicketCoreSystem {
    public static void main(String[] args) {
        // 启动Socket服务器
        System.out.println("=== 启动票务核心系统 ===");

        TicketServiceSocketAdapter adapter = new TicketServiceSocketAdapter();
        TicketServer server = new TicketServer(adapter);

        // 在新线程中启动服务器
        new Thread(() -> {
            server.start();
        }).start();

        // 🔧 新增：启动监控界面
//        System.out.println("启动车次监控界面...");
//        Application.launch(TicketCoreUI.class, args);
    }
}