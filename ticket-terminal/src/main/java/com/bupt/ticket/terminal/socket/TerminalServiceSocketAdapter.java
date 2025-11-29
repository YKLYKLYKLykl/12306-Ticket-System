package com.bupt.ticket.terminal.socket;

import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.common.config.AppConfig;

import java.io.*;
import java.net.Socket;
import java.net.SocketTimeoutException;

/**
 * Socket通信适配器 - 纯通信版本
 * 职责：只负责建立连接、发送消息、接收响应
 * 不包含任何业务逻辑
 */
public class TerminalServiceSocketAdapter {
    private String host;
    private int port;
    private boolean useMockMode;

    // 纯通信字段
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private boolean connected = false;

    public TerminalServiceSocketAdapter() {
        this.useMockMode = NetworkConfig.useMock();

        if (!this.useMockMode) {
            // 真实模式：获取配置并连接
            this.host = NetworkConfig.getCoreServerHost();
            this.port = NetworkConfig.getCoreServerPort();

            try {
                connect();
            } catch (IOException e) {
                System.err.println("❌ 初始连接失败: " + e.getMessage());
            }
        } else {
            // Mock模式：不需要真实连接，设置默认值
            this.host = "localhost";
            this.port = AppConfig.Socket.CORE_PORT;
            System.out.println("🎭 Mock模式，使用模拟通信");
        }
    }

    /**
     * 建立长连接 - 纯通信方法
     */
    public void connect() throws IOException {
        if (connected) {
            System.out.println("⚠️ 连接已建立，跳过重复连接");
            return;
        }

        if (useMockMode) {
            throw new IllegalStateException("Mock模式下不应建立真实连接");
        }

        int retryCount = 0;
        final int maxRetries = 3;
        final long retryInterval = 2000; // 2秒重试间隔

        while (retryCount < maxRetries) {
            try {
                System.out.println("🔗 尝试连接服务器: " + host + ":" + port + " (尝试 " + (retryCount + 1) + "/" + maxRetries + ")");

                this.socket = new Socket();
                this.socket.connect(new java.net.InetSocketAddress(host, port), AppConfig.Socket.TIMEOUT_MS);
                this.socket.setSoTimeout(5000); // 5秒读取超时

                this.out = new PrintWriter(
                        new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                this.in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), "UTF-8"));
                this.connected = true;

                System.out.println("✅ 连接建立成功: " + host + ":" + port);
                return;

            } catch (IOException e) {
                retryCount++;
                this.connected = false;

                if (retryCount < maxRetries) {
                    System.err.println("❌ 连接失败，" + retryInterval + "ms后重试... (" + e.getMessage() + ")");
                    try {
                        Thread.sleep(retryInterval);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("连接重试被中断", ie);
                    }
                } else {
                    System.err.println("❌ 连接失败，已达最大重试次数: " + e.getMessage());
                    throw e;
                }
            }
        }
    }

    /**
     * 断开连接 - 纯通信方法
     */
    public void disconnect() {
        try {
            if (in != null) {
                in.close();
                in = null;
            }
            if (out != null) {
                out.close();
                out = null;
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
                socket = null;
            }
            connected = false;
            System.out.println("🔌 断开长连接");
        } catch (IOException e) {
            System.err.println("❌ 断开连接时出错: " + e.getMessage());
        }
    }

    /**
     * 重新连接 - 纯通信方法
     */
    public boolean reconnect() {
        if (useMockMode) {
            System.out.println("🎭 Mock模式，无需重新连接");
            return true;
        }

        System.out.println("🔄 尝试重新连接...");
        disconnect(); // 先清理旧连接
        try {
            connect();
            return true;
        } catch (IOException e) {
            System.err.println("❌ 重新连接失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 检查连接状态 - 纯通信方法
     */
    public boolean isConnected() {
        if (useMockMode) {
            return true; // Mock模式始终返回连接正常
        }
        return connected && socket != null && !socket.isClosed() && socket.isConnected();
    }

    /**
     * 发送请求 - 纯通信方法
     * 只负责消息的序列化、发送、接收、反序列化
     * 不包含任何业务逻辑处理
     */
    public SocketMessage sendRequest(SocketMessage request) throws IOException {
        if (useMockMode) {
            throw new IllegalStateException("Mock模式下不应调用Socket适配器");
        }

        if (!connected) {
            System.out.println("🔄 连接未建立，尝试连接...");
            connect();
        }

        try {
            // 1. 序列化消息 - 纯技术操作
            String requestJson = JsonUtils.toJson(request);
            System.out.println("📤 发送请求到 " + host + ":" + port + " - 类型: " + request.getType());

            // 2. 发送消息 - 纯技术操作
            out.println(requestJson);

            // 3. 接收响应 - 纯技术操作
            String responseJson = in.readLine();
            if (responseJson == null) {
                throw new IOException("服务器无响应，连接可能已断开");
            }

            // 4. 反序列化响应 - 纯技术操作
            SocketMessage response = JsonUtils.fromJson(responseJson, SocketMessage.class);
            System.out.println("📥 收到响应: " + response.getType());

            return response;

        } catch (SocketTimeoutException e) {
            System.err.println("⏰ 读取响应超时");
            throw new IOException("读取响应超时", e);
        } catch (IOException e) {
            connected = false; // 标记连接断开
            System.err.println("❌ 通信异常: " + e.getMessage());
            throw e;
        }
    }

    /**
     * 获取连接信息 - 用于监控和调试
     */
    public String getConnectionInfo() {
        if (useMockMode) {
            return "Mock模式 - 无真实连接";
        }
        return String.format("连接状态: %s, 目标: %s:%d",
                connected ? "已连接" : "未连接", host, port);
    }
}