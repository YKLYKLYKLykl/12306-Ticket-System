package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.core.config.CoreConfig;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 票务系统核心Socket服务器 - 长连接版本
 * 基于JDK 21虚拟线程实现高并发连接处理
 */
public class TicketServer {
    private ServerSocket serverSocket;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private final AtomicInteger connectionCount = new AtomicInteger(0);

    // 客户端连接管理：客户端ID -> 客户端处理器
    private final ConcurrentHashMap<String, ClientHandler> clientHandlers = new ConcurrentHashMap<>();
    private final TicketServiceSocketAdapter ticketServiceAdapter;

    // 🔧 架构师新增：静态实例引用，便于Service层获取状态
    private static TicketServer instance;

    public TicketServer(TicketServiceSocketAdapter ticketServiceAdapter) {
        this.ticketServiceAdapter = ticketServiceAdapter;
        instance = this; // 注册实例
    }


        /**
         * 启动Socket服务器
         */
    public void start() {
        if (isRunning.get()) {
            System.out.println("⚠️ 服务器已经在运行中");
            return;
        }

        try {
            serverSocket = new ServerSocket(AppConfig.Socket.CORE_PORT);
            serverSocket.setSoTimeout(1000); // 设置accept超时，便于优雅关闭

            isRunning.set(true);
            System.out.println("🎯 票务系统Socket服务器启动成功（长连接模式）");
            System.out.println("📍 监听端口: " + AppConfig.Socket.CORE_PORT);
            System.out.println("🚀 虚拟线程模式: " + CoreConfig.Server.USE_VIRTUAL_THREADS);
            System.out.println("📊 最大连接数: " + CoreConfig.Server.MAX_CLIENTS);

            // 主监听循环
            while (isRunning.get()) {
                try {
                    Socket clientSocket = serverSocket.accept();

                    // 检查连接数限制
                    if (connectionCount.get() >= CoreConfig.Server.MAX_CLIENTS) {
                        System.out.println("⚠️ 连接数已达上限，拒绝新连接");
                        rejectConnection(clientSocket);
                        continue;
                    }

                    handleNewConnection(clientSocket);

                } catch (SocketTimeoutException e) {
                    continue; // 超时正常，用于检查运行状态
                } catch (IOException e) {
                    if (isRunning.get()) {
                        System.err.println("❌ 接受客户端连接时发生错误: " + e.getMessage());
                    }
                    break;
                }
            }

        } catch (IOException e) {
            System.err.println("❌ 启动Socket服务器失败: " + e.getMessage());
            e.printStackTrace();
        } finally {
            stop();
        }
    }

    /**
     * 处理新客户端连接
     */
    private void handleNewConnection(Socket clientSocket) {
        int currentCount = connectionCount.incrementAndGet();
        String clientInfo = clientSocket.getInetAddress() + ":" + clientSocket.getPort();

        System.out.println("🔗 新客户端连接: " + clientInfo);
        System.out.println("📈 当前连接数: " + currentCount + "/" + CoreConfig.Server.MAX_CLIENTS);

        // 创建客户端处理器，传入this引用
        ClientHandler clientHandler = new ClientHandler(clientSocket, ticketServiceAdapter, this);

        // 使用虚拟线程处理客户端通信
        if (CoreConfig.Server.USE_VIRTUAL_THREADS) {
            Thread.startVirtualThread(() -> {
                clientHandler.run();
                connectionCount.decrementAndGet();
                System.out.println("🔌 客户端断开连接: " + clientInfo);
            });
        } else {
            new Thread(() -> {
                clientHandler.run();
                connectionCount.decrementAndGet();
                System.out.println("🔌 客户端断开连接: " + clientInfo);
            }).start();
        }
    }

    /**
     * 拒绝连接
     */
    private void rejectConnection(Socket clientSocket) {
        try {
            PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true);
            SocketMessage rejectMsg = new SocketMessage(
                    MessageType.ERROR_RESPONSE,
                    "服务器连接数已达上限，请稍后重试"
            );
            out.println(JsonUtils.toJson(rejectMsg));
            clientSocket.close();
        } catch (IOException e) {
            System.err.println("关闭拒绝连接时发生错误: " + e.getMessage());
        }
    }

    /**
     * 优雅停止服务器
     */
    public void stop() {
        if (!isRunning.getAndSet(false)) return;

        System.out.println("🛑 正在停止票务系统服务器...");

        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
            closeAllClientConnections();
            System.out.println("✅ 票务系统服务器已停止");
        } catch (IOException e) {
            System.err.println("❌ 停止服务器时发生错误: " + e.getMessage());
        }
    }

    /**
     * 关闭所有客户端连接
     */
    private void closeAllClientConnections() {
        System.out.println("🔌 正在关闭所有客户端连接...");
        clientHandlers.values().forEach(ClientHandler::close);
        clientHandlers.clear();
    }

    /**
     * 注册客户端处理器
     */
    public void registerClientHandler(String clientId, ClientHandler handler) {
        clientHandlers.put(clientId, handler);
        System.out.println("📝 注册客户端: " + clientId);
    }

    /**
     * 注销客户端处理器
     */
    public void unregisterClientHandler(String clientId) {
        clientHandlers.remove(clientId);
        System.out.println("📝 注销客户端: " + clientId);
    }

    /**
     * 向特定客户端发送消息
     */
    public boolean sendToClient(String clientId, SocketMessage message) {
        ClientHandler handler = clientHandlers.get(clientId);
        if (handler != null && handler.isConnected()) {
            return handler.sendMessage(message);
        } else {
            System.out.println("⚠️ 客户端未连接或不存在: " + clientId);
            return false;
        }
    }

    /**
     * 广播消息给所有客户端
     */
    public void broadcastToAllClients(SocketMessage message) {
        System.out.println("📢 广播消息给 " + clientHandlers.size() + " 个客户端");
        clientHandlers.forEach((clientId, handler) -> {
            if (handler.isConnected()) {
                handler.sendMessage(message);
            }
        });
    }


    // 新增：获取当前所有连接的客户端信息
    public static java.util.List<ClientHandler> getAllClients() {
        if (instance == null) return java.util.Collections.emptyList();
        return new java.util.ArrayList<>(instance.clientHandlers.values());
    }
}