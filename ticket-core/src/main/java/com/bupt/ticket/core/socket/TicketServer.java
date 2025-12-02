package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.config.NetworkConfig;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 票务系统 Socket 服务器 - 高并发优化版
 */
public class TicketServer {

    private final int port;
    private volatile boolean isRunning = true;
    private final TicketServiceSocketAdapter socketAdapter;

    // 使用 CachedThreadPool，它会根据需要创建新线程，但在以前构造的线程可用时将重用它们。
    // 这对于执行许多短期异步任务的程序而言，通常会提高性能。
    private final ExecutorService threadPool;

    public TicketServer(TicketServiceSocketAdapter adapter) {
        this.port = NetworkConfig.getCoreServerPort();
        this.socketAdapter = adapter;
        this.threadPool = Executors.newCachedThreadPool();
    }

    public void start() {
        try (ServerSocket serverSocket = new ServerSocket(port)) {
            System.out.println("🚀 票务核心服务器启动，监听端口: " + port);

            while (isRunning) {
                try {
                    // 1. 接受连接（阻塞等待）
                    Socket clientSocket = serverSocket.accept();

                    // 2. 设置 Socket 选项，优化延迟
                    clientSocket.setTcpNoDelay(true); // 禁用 Nagle 算法，减少延迟
                    clientSocket.setSoTimeout(20000); // 服务端读取超时设置为 20秒

                    System.out.println("🔗 [Server] 接受新连接: " + clientSocket.getInetAddress());

                    // 3. 将连接交给线程池立即处理
                    threadPool.submit(new ClientHandler(clientSocket, socketAdapter));

                } catch (IOException e) {
                    if (isRunning) {
                        System.err.println("❌ 接受连接失败: " + e.getMessage());
                    }
                }
            }
        } catch (IOException e) {
            System.err.println("❌ 服务器启动失败: " + e.getMessage());
            e.printStackTrace();
        } finally {
            threadPool.shutdown();
        }
    }

    public void stop() {
        isRunning = false;
    }
}