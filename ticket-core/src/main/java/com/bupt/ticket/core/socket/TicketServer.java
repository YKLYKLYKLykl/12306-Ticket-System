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
 * 票务系统核心Socket服务器
 * 基于JDK 21虚拟线程实现高并发连接处理
 * 负责接收购票终端和票源系统的网络连接
 * - 监听端口，接受客户端连接
 * - 管理所有客户端连接的生命周期
 * - 提供消息广播和定向发送能力
 */
public class TicketServer {
    private ServerSocket serverSocket;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private final AtomicInteger connectionCount = new AtomicInteger(0);

    // 客户端连接管理：终端ID -> 客户端处理器
    private final ConcurrentHashMap<String, ClientHandler> clientHandlers = new ConcurrentHashMap<>();

    // 业务服务引用（通过构造函数注入）
    private final TicketServiceSocketAdapter ticketServiceAdapter;

    /**
     * 构造函数 - 依赖注入业务适配器
     */
    public TicketServer(TicketServiceSocketAdapter ticketServiceAdapter) {
        this.ticketServiceAdapter = ticketServiceAdapter;
    }

    /**
     * 启动Socket服务器
     * 核心方法：绑定端口，开始监听客户端连接
     */
    public void start() {
        if (isRunning.get()) {
            System.out.println("⚠️ 服务器已经在运行中");
            return;
        }

        try {
            // 创建服务器Socket，绑定配置的端口
            serverSocket = new ServerSocket(AppConfig.Socket.CORE_PORT);
            serverSocket.setSoTimeout(1000); // 设置accept超时，便于优雅关闭

            isRunning.set(true);
            System.out.println("🎯 票务系统Socket服务器启动成功");
            System.out.println("📍 监听端口: " + AppConfig.Socket.CORE_PORT);
            System.out.println("🚀 虚拟线程模式: " + CoreConfig.Server.USE_VIRTUAL_THREADS);
            System.out.println("📊 最大连接数: " + CoreConfig.Server.MAX_CLIENTS);

            // 主监听循环
            while (isRunning.get()) {
                try {
                    // 接受客户端连接（会阻塞直到有连接或超时，最多等待1秒）
                    Socket clientSocket = serverSocket.accept();

                    // 检查连接数限制
                    if (connectionCount.get() >= CoreConfig.Server.MAX_CLIENTS) {
                        System.out.println("⚠️ 连接数已达上限，拒绝新连接");
                        rejectConnection(clientSocket);
                        continue;
                    }

                    // 为每个客户端连接创建处理器
                    handleNewConnection(clientSocket);

                } catch (SocketTimeoutException e) {
                    // 超时是正常的，用于检查服务器运行状态
                    continue;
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
            stop(); // 确保资源清理
        }
    }

    /**
     * 处理新客户端连接
     * 使用虚拟线程为每个连接创建独立的处理器
     */
    private void handleNewConnection(Socket clientSocket) {
        int currentCount = connectionCount.incrementAndGet();
        String clientInfo = clientSocket.getInetAddress() + ":" + clientSocket.getPort();

        System.out.println("🔗 新客户端连接: " + clientInfo);
        System.out.println("📈 当前连接数: " + currentCount + "/" + CoreConfig.Server.MAX_CLIENTS);

        // 创建客户端处理器，传入this引用以便ClientHandler可以回调
        ClientHandler clientHandler = new ClientHandler(clientSocket, ticketServiceAdapter, this);

        // 使用虚拟线程处理客户端通信
        if (CoreConfig.Server.USE_VIRTUAL_THREADS) {
            Thread.startVirtualThread(() -> {
                clientHandler.run();    // 在新虚拟线程中运行处理器
                connectionCount.decrementAndGet();  // 连接计数减少
                System.out.println("🔌 客户端断开连接: " + clientInfo);
            });
        } else {
            // 传统线程模式（备选）
            new Thread(() -> {
                clientHandler.run();
                connectionCount.decrementAndGet();
                System.out.println("🔌 客户端断开连接: " + clientInfo);
            }).start();
        }
    }

    /**
     * 拒绝连接（连接数超限时）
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
     * 停止接受新连接，等待现有连接处理完成
     */
    public void stop() {
        if (!isRunning.getAndSet(false)) {
            return;
        }

        System.out.println("🛑 正在停止票务系统服务器...");

        try {
            // 关闭服务器Socket（这会中断accept阻塞）
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }

            // 关闭所有客户端连接
            closeAllClientConnections();

            System.out.println("✅ 票务系统服务器已停止");
            System.out.println("📊 最终连接数: " + connectionCount.get());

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
     * 注册客户端处理器 - 写者操作
     * 修改clientHandlers映射，需要同步控制
     */
    public void registerClientHandler(String clientId, ClientHandler handler) {
        // 写入操作 - ConcurrentHashMap.put() 内部有同步机制
        clientHandlers.put(clientId, handler);
        System.out.println("📝 注册客户端: " + clientId);
    }

    /**
     * 注销客户端处理器 - 写者操作
     * 修改clientHandlers映射，需要同步控制
     */
    public void unregisterClientHandler(String clientId) {
        // 写入操作 - ConcurrentHashMap.remove() 内部有同步机制
        clientHandlers.remove(clientId);
        System.out.println("📝 注销客户端: " + clientId);
    }

    /**
     * 向特定客户端发送消息 - 读者操作
     * 用于主动推送（如状态更新、超时通知）
     * 多个线程可以同时读取clientHandlers
     */
    public boolean sendToClient(String clientId, SocketMessage message) {
        // 读取操作 - ConcurrentHashMap.get() 允许多个读者同时访问
        ClientHandler handler = clientHandlers.get(clientId);

        if (handler != null && handler.isConnected()) {
            return handler.sendMessage(message);  // 发送消息
        } else {
            System.out.println("⚠️ 客户端未连接或不存在: " + clientId);
            return false;
        }
    }

    /**
     * 广播消息给所有客户端 - 读者操作
     * 用于全局状态同步（如余票更新）
     * 遍历所有客户端，但不修改映射
     */
    public void broadcastToAllClients(SocketMessage message) {
        System.out.println("📢 广播消息给 " + clientHandlers.size() + " 个客户端");

        // 遍历读取 - 多个线程可以同时执行
        clientHandlers.forEach((clientId, handler) -> {
            if (handler.isConnected()) {
                handler.sendMessage(message);  // 发送消息
            }
        });
    }

    /**
     * 获取服务器运行状态
     */
    public ServerStatus getServerStatus() {
        return new ServerStatus(
                isRunning.get(),
                connectionCount.get(),
                clientHandlers.size(),
                CoreConfig.Server.MAX_CLIENTS
        );
    }

    /**
     * 服务器状态信息内部类
     */
    public static class ServerStatus {
        public final boolean isRunning;
        public final int currentConnections;
        public final int registeredClients;
        public final int maxConnections;

        public ServerStatus(boolean isRunning, int currentConnections,
                            int registeredClients, int maxConnections) {
            this.isRunning = isRunning;
            this.currentConnections = currentConnections;
            this.registeredClients = registeredClients;
            this.maxConnections = maxConnections;
        }

        @Override
        public String toString() {
            return String.format(
                    "ServerStatus[运行:%s, 连接:%d/%d, 注册客户端:%d]",
                    isRunning ? "是" : "否",
                    currentConnections, maxConnections,
                    registeredClients
            );
        }
    }

    /**
     * 测试用的主方法
     */
    static void main(String[] args) {
        System.out.println("🧪 启动TicketServer测试...");

        // 创建Mock适配器用于测试
        TicketServiceSocketAdapter mockAdapter = new TicketServiceSocketAdapter() {
            @Override
            public SocketMessage handleMessage(SocketMessage message) {
                System.out.println("📨 收到测试消息: " + message.getType());
                return message.createResponse("测试响应");
            }
        };

        TicketServer server = new TicketServer(mockAdapter);

        // 添加关闭钩子，确保优雅退出
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));

        // 启动服务器
        server.start();
    }
}