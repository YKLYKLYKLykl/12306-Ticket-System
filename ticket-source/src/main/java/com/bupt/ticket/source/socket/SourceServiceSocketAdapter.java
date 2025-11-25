package com.bupt.ticket.source.socket;

import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.source.service.SourceService;
import com.bupt.ticket.source.config.SourceConfig;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class SourceServiceSocketAdapter {
    private SourceService sourceService;
    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;
    private boolean running;
    private ScheduledExecutorService heartbeatExecutor;
    private boolean connectedToCore;

    public SourceServiceSocketAdapter(SourceService sourceService) {
        this.sourceService = sourceService;
        this.running = false;
        this.connectedToCore = false;
    }

    public void start() {
        if (running) {
            return;
        }

        running = true;

        // 只有在非Mock模式下才尝试连接核心系统
        if (!NetworkConfig.useMock()) {
            connectToCore();
            startHeartbeat();
        } else {
            System.out.println("Mock模式：跳过核心系统连接");
            this.connectedToCore = true; // Mock模式下标记为已连接
        }
    }

    public void stop() {
        running = false;

        if (heartbeatExecutor != null) {
            heartbeatExecutor.shutdown();
        }

        closeConnection();
    }

    private void connectToCore() {
        new Thread(() -> {
            int retryCount = 0;
            while (running && retryCount < SourceConfig.MAX_RETRY_COUNT) {
                try {
                    String host = NetworkConfig.getCoreServerHost();
                    int port = NetworkConfig.getCoreServerPort();

                    System.out.println("尝试连接到核心系统 (" + (retryCount + 1) + "/" + SourceConfig.MAX_RETRY_COUNT + "): " + host + ":" + port);
                    socket = new Socket(host, port);
                    socket.setSoTimeout(AppConfig.Socket.TIMEOUT_MS);

                    reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                    writer = new PrintWriter(socket.getOutputStream(), true);

                    System.out.println("✅ 成功连接到核心系统");
                    retryCount = 0; // 重置重试计数
                    this.connectedToCore = true;

                    // 发送注册消息
                    sendRegisterMessage();

                    // 开始监听消息
                    listenForMessages();

                } catch (IOException e) {
                    retryCount++;
                    System.out.println("❌ 连接核心系统失败 (" + retryCount + "/" + SourceConfig.MAX_RETRY_COUNT + "): " + e.getMessage());
                    this.connectedToCore = false;

                    if (retryCount >= SourceConfig.MAX_RETRY_COUNT) {
                        System.out.println("⚠️ 达到最大重试次数，转为单机模式运行");
                        break;
                    }

                    // 等待后重试
                    try {
                        Thread.sleep(SourceConfig.CONNECTION_RETRY_DELAY_MS);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }

            if (running && !connectedToCore) {
                System.out.println("🔶 单机模式：无法连接到核心系统，但系统可以正常操作本地数据");
            }
        }).start();
    }

    private void sendRegisterMessage() {
        try {
            SocketMessage registerMsg = new SocketMessage(
                    com.bupt.ticket.common.constants.MessageType.TERMINAL_REGISTER,
                    "SOURCE_SYSTEM",
                    "source-system",
                    "ticket-core"
            );

            sendMessage(registerMsg);
        } catch (Exception e) {
            System.out.println("发送注册消息失败: " + e.getMessage());
        }
    }

    private void listenForMessages() {
        try {
            String line;
            while (running && connectedToCore && (line = reader.readLine()) != null) {
                processMessage(line);
            }
        } catch (IOException e) {
            System.out.println("读取消息失败: " + e.getMessage());
            this.connectedToCore = false;
        } finally {
            closeConnection();
        }
    }

    private void processMessage(String messageJson) {
        try {
            SocketMessage message = JsonUtils.safeFromJson(messageJson, SocketMessage.class);
            if (message != null) {
                SocketMessage response = sourceService.handleMessage(message);

                if (response != null) {
                    sendMessage(response);
                }
            }
        } catch (Exception e) {
            System.out.println("处理消息失败: " + e.getMessage());
        }
    }

    public boolean sendMessage(SocketMessage message) {
        if (writer == null || !connectedToCore) {
            System.out.println("无法发送消息：未连接到核心系统");
            return false;
        }

        try {
            String json = JsonUtils.toJson(message);
            writer.println(json);
            return true;
        } catch (Exception e) {
            System.out.println("发送消息失败: " + e.getMessage());
            this.connectedToCore = false;
            return false;
        }
    }

    private void startHeartbeat() {
        heartbeatExecutor = Executors.newSingleThreadScheduledExecutor();
        heartbeatExecutor.scheduleAtFixedRate(() -> {
            if (running && connectedToCore && writer != null) {
                try {
                    SocketMessage heartbeat = new SocketMessage(
                            com.bupt.ticket.common.constants.MessageType.HEARTBEAT,
                            "PING",
                            "source-system",
                            "ticket-core"
                    );
                    sendMessage(heartbeat);
                } catch (Exception e) {
                    System.out.println("发送心跳失败: " + e.getMessage());
                    this.connectedToCore = false;
                }
            }
        }, 0, AppConfig.Socket.HEARTBEAT_INTERVAL / 1000, TimeUnit.SECONDS);
    }

    private void closeConnection() {
        try {
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            System.out.println("关闭连接时发生错误: " + e.getMessage());
        }

        reader = null;
        writer = null;
        socket = null;
        this.connectedToCore = false;
    }

    public boolean isConnectedToCore() {
        return connectedToCore;
    }
}