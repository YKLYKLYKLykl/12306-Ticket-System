package com.bupt.ticket.source.socket;

import com.bupt.ticket.common.constants.MessageType;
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

    public SourceServiceSocketAdapter() {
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
        if (connectedToCore) {
            System.out.println("⚠️ 已连接到核心系统，跳过重复连接");
            return;
        }

        new Thread(() -> {
            int retryCount = 0;
            while (running) {
                try {
                    // 🔧 新增：再次检查，避免重复连接
                    if (connectedToCore) {
                        break;
                    }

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
                    MessageType.SOURCE_REGISTER,  // ✅ 改为正确的注册类型
                    "SOURCE_SYSTEM",
                    "source-system",
                    "ticket-core"
            );

            sendMessage(registerMsg);
            System.out.println("✅ 发送票源注册消息: " + MessageType.SOURCE_REGISTER);
        } catch (Exception e) {
            System.out.println("发送注册消息失败: " + e.getMessage());
        }
    }

    private void listenForMessages() {
        try {
            String line;
            while (running && connectedToCore) {
                try {
                    line = reader.readLine();
                    if (line == null) {
                        // 连接被对方关闭
                        System.out.println("🔌 连接被核心系统关闭");
                        break;
                    }
                    processMessage(line);
                } catch (java.net.SocketTimeoutException e) {
                    // 🔧 超时是正常的，继续循环等待
                    // System.out.println("⏰ 读取超时，继续等待..."); // 可以注释掉减少日志
                    continue;
                }
            }
        } catch (IOException e) {
            System.out.println("读取消息失败: " + e.getMessage());
            this.connectedToCore = false;
        } finally {
            closeConnection();

            // 🔧 如果还在运行状态但连接断开，尝试重连
            if (running && !connectedToCore) {
                System.out.println("🔄 连接断开，尝试重新连接...");
                connectToCore();
            }
        }
    }

    private void processMessage(String messageJson) {
        try {
            SocketMessage message = JsonUtils.safeFromJson(messageJson, SocketMessage.class);
            if (message != null) {
                System.out.println("📨 收到消息 - 类型: " + message.getType() + ", 数据: " + message.getData());

                // 🔧 增强：处理SYNC_TRAIN_INFO响应（来自核心系统的同步确认）
                if (message.getType() == MessageType.SYNC_TRAIN_INFO) {
                    System.out.println("✅ 收到车次同步响应: " + message.getData());
                    this.connectedToCore = true; // 保持连接状态
                    return; // 直接返回，不交给sourceService处理
                }

                // 🔧 增强：处理HEARTBEAT消息
                if (message.getType() == MessageType.HEARTBEAT) {
                    // 判断是心跳请求还是心跳响应
                    if ("PING".equals(message.getData())) {
                        System.out.println("💓 收到心跳请求，发送响应");
                        // 这是心跳请求，需要回复
                        SocketMessage heartbeatResponse = message.createResponse("PONG");
                        heartbeatResponse.setType(MessageType.HEARTBEAT);
                        sendMessage(heartbeatResponse);
                    } else if ("PONG".equals(message.getData())) {
                        System.out.println("💓 收到心跳响应，连接正常");
                        // 这是心跳响应，不需要回复，只需更新连接状态
                        this.connectedToCore = true;
                    } else {
                        System.out.println("💓 收到心跳消息: " + message.getData());
                    }
                    return; // 心跳消息处理完毕，不交给业务层
                }

                // 🔧 新增：处理SOURCE_REGISTER响应（来自票务核心的注册确认）
                if (message.getType() == MessageType.SOURCE_REGISTER) {
                    System.out.println("✅ 收到票源注册响应: " + message.getData());
                    this.connectedToCore = true; // 标记为已连接
                    return; // 直接返回，不交给sourceService处理
                }

                // 🔧 新增：处理其他响应类型，避免当作请求处理
                if (isResponseMessage(message.getType())) {
                    System.out.println("📨 收到响应消息: " + message.getType() + " - " + message.getData());
                    return; // 响应消息不交给业务层处理
                }

                // 原有的消息处理逻辑
                SocketMessage response = sourceService.handleMessage(message);

                if (response != null) {
                    sendMessage(response);
                }
            }
        } catch (Exception e) {
            System.out.println("处理消息失败: " + e.getMessage());
        }
    }

    // 🔧 新增：判断消息类型是否为响应
    private boolean isResponseMessage(MessageType messageType) {
        return messageType == MessageType.SOURCE_REGISTER ||
                messageType == MessageType.LOCK_TICKET_RESPONSE ||
                messageType == MessageType.REFUND_RESPONSE ||
                messageType == MessageType.SYNC_TRAIN_INFO || // 🔧 新增：同步响应
                messageType == MessageType.ADD_NEW_TRAIN ||   // 🔧 新增：新增车次响应
                messageType == MessageType.QUERY_TRAIN_INVENTORY || // 🔧 新增：查询响应
                messageType.name().endsWith("_RESPONSE");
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
                    // 🔧 修正：发送明确的心跳请求，不是响应
                    SocketMessage heartbeat = new SocketMessage(
                            MessageType.HEARTBEAT,
                            "PING",  // 明确标记为心跳请求
                            "source-system",
                            "ticket-core"
                    );
                    boolean sent = sendMessage(heartbeat);
                    if (sent) {
                        System.out.println("💓 发送心跳请求");
                    }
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
        // 🔧 修复：不仅检查标记，还要检查实际连接状态
        boolean actuallyConnected = connectedToCore &&
                socket != null &&
                !socket.isClosed() &&
                socket.isConnected();

        if (connectedToCore && !actuallyConnected) {
            System.out.println("🔄 连接状态不一致，修正为: false");
            connectedToCore = false;
        }

        return connectedToCore;
    }

    public void setSourceService(SourceService sourceService) {
        this.sourceService = sourceService;
        System.out.println("✅ 设置 SourceService 依赖注入完成");
    }

    // 添加连接状态诊断方法
    public void debugConnectionStatus() {
        System.out.println("🔍 连接状态诊断 - " +
                "connectedToCore: " + connectedToCore + ", " +
                "socket: " + (socket != null) + ", " +
                "writer: " + (writer != null) + ", " +
                "running: " + running);
    }
}