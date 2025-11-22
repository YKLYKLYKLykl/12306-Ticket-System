package com.bupt.ticket.core;

import com.bupt.ticket.core.socket.TicketServer;
import com.bupt.ticket.core.socket.TicketServiceSocketAdapter;

// 在TicketCoreSystem中测试
public class TicketCoreSystem {
    public static void main(String[] args) {
        // 创建适配器
        TicketServiceSocketAdapter adapter = new TicketServiceSocketAdapter();

        // 创建服务器
        TicketServer server = new TicketServer(adapter);

        // 启动服务器
        server.start();
    }
}