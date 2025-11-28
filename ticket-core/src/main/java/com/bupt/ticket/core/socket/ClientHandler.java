package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.ErrorCode;

import java.io.*;
import java.net.Socket;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 客户端连接处理器
 * 每个客户端连接对应一个独立的ClientHandler实例
 * 负责消息接收、解析、路由和响应
 * - 管理单个客户端连接的完整生命周期
 * - 处理消息的接收、解析和响应
 * - 维护客户端状态和心跳检测
 */
public class ClientHandler implements Runnable {
    private final Socket clientSocket;
    private final TicketServiceSocketAdapter serviceAdapter;
    private final TicketServer ticketServer;  // 新增：服务器引用
    private BufferedReader reader;
    private PrintWriter writer;

    // 连接状态管理
    private final AtomicBoolean isConnected = new AtomicBoolean(false);
    private final AtomicBoolean isRunning = new AtomicBoolean(false);

    // 客户端标识信息
    private String clientId;
    private String clientType; // "terminal" 或 "source"
    private LocalDateTime connectTime;
    private LocalDateTime lastHeartbeat;

    /**
     * 构造函数
     */
    public ClientHandler(Socket clientSocket, TicketServiceSocketAdapter serviceAdapter, TicketServer ticketServer) {
        this.clientSocket = clientSocket;
        this.serviceAdapter = serviceAdapter;
        this.ticketServer = ticketServer;  // 新增
        this.connectTime = LocalDateTime.now();
    }

    /**
     * 主运行方法 - 处理客户端通信生命周期
     */
    @Override
    public void run() {
        if (!initializeConnection()) {
            return;
        }

        isRunning.set(true);
        System.out.println("🟢 开始处理客户端连接: " + getClientInfo());

        try {
            // 主消息处理循环，持续读取消息直到连接断开
            while (isRunning.get() && isConnected.get()) {
                String messageJson = readMessage();
                if (messageJson == null) {
                    // 连接已关闭或读取超时
                    break;
                }

                processMessage(messageJson);
            }
        } catch (Exception e) {
            System.err.println("❌ 客户端处理异常: " + e.getMessage());
            e.printStackTrace();
        } finally {
            close();
        }
    }

    /**
     * 初始化连接资源
     */
    private boolean initializeConnection() {
        try {
            // 设置Socket超时
            clientSocket.setSoTimeout(AppConfig.Socket.TIMEOUT_MS);

            // 创建输入输出流
            reader = new BufferedReader(
                    new InputStreamReader(clientSocket.getInputStream(), "UTF-8"));
            writer = new PrintWriter(
                    new OutputStreamWriter(clientSocket.getOutputStream(), "UTF-8"), true);

            isConnected.set(true);
            return true;

        } catch (IOException e) {
            System.err.println("❌ 初始化客户端连接失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 读取客户端消息
     */
    private String readMessage() {
        try {
            // 读取一行JSON消息（阻塞式读取）
            String messageJson = reader.readLine();
            if (messageJson == null) {
                // 客户端主动关闭连接
                System.out.println("📭 客户端关闭连接: " + getClientInfo());
                return null;
            }

            // 更新最后活动时间
            updateLastActivity();

            return messageJson;

        } catch (java.net.SocketTimeoutException e) {
            // 读取超时是正常的，用于检查连接状态
            return "";
        } catch (IOException e) {
            if (isRunning.get()) {
                System.err.println("❌ 读取客户端消息失败: " + e.getMessage());
            }
            return null;
        }
    }

    /**
     * 处理接收到的消息
     */
    private void processMessage(String messageJson) {
        if (messageJson == null || messageJson.trim().isEmpty()) {
            return;
        }

        try {
            // 先打印原始JSON用于调试
            System.out.println("🔧 原始消息JSON: " + messageJson);

            // JSON反序列化
            SocketMessage request = JsonUtils.safeFromJson(messageJson, SocketMessage.class);
            if (request == null) {
                System.err.println("❌ JSON反序列化失败，消息格式错误");
                sendErrorResponse("无效的消息格式");
                return;
            }

            // 打印解析后的消息详情
            System.out.println("✅ 解析后消息: type=" + request.getType() +
                    ", source=" + request.getSource() +
                    ", destination=" + request.getDestination());

            // 🔧 新增：过滤错误响应，避免循环
            if (request.getType() == MessageType.ERROR_RESPONSE) {
                System.out.println("⚠️ 收到错误响应，停止处理避免循环: " + request.getData());

                // 如果是票源系统相关的错误，记录详细信息
                if (request.getSource() != null && request.getSource().equals("source-system")) {
                    System.out.println("🔍 票源系统错误详情: " + request.getData());
                }

                return; // 直接返回，不继续处理错误响应
            }

            // 更新客户端标识（首次消息时注册）
            if (clientId == null && request.getSource() != null) {
                registerClient(request.getSource(), request.getType());
            }

            // 记录消息流水
            logMessage("接收", request);

            // 心跳消息特殊处理
            if (request.isHeartbeat()) {
                handleHeartbeat(request);
                return;
            }

            // 路由到业务适配器处理
            SocketMessage response = serviceAdapter.handleMessage(request);

            // 发送响应
            if (response != null) {
                sendMessage(response);
            }

        } catch (Exception e) {
            System.err.println("❌ 处理消息异常: " + e.getMessage());
            e.printStackTrace();
            sendErrorResponse("消息处理失败: " + e.getMessage());
        }
    }

    /**
     * 处理心跳消息
     */
    private SocketMessage handleHeartbeat(SocketMessage request) {
        try {
            // 🔧 修复：安全处理可能为null的数据
            Object data = request.getData();
            String dataStr = (data != null) ? data.toString() : "null";

            System.out.println("💓 收到心跳消息: " + dataStr);

            // 判断是心跳请求还是心跳响应
            if ("PING".equals(data)) {
                System.out.println("💓 收到心跳请求，发送响应");
                // 这是心跳请求，需要回复
                SocketMessage heartbeatResponse = request.createResponse("PONG");
                heartbeatResponse.setType(MessageType.HEARTBEAT);
                return heartbeatResponse;
            } else if ("PONG".equals(data)) {
                System.out.println("💓 收到心跳响应，连接正常");
                // 这是心跳响应，不需要回复
                return null;
            } else {
                // 🔧 修复：处理未知类型或null数据
                System.out.println("💓 收到未知心跳消息，默认回复PONG");
                SocketMessage heartbeatResponse = request.createResponse("PONG");
                heartbeatResponse.setType(MessageType.HEARTBEAT);
                return heartbeatResponse;
            }
        } catch (Exception e) {
            // 🔧 修复：异常处理，避免崩溃
            System.err.println("❌ 处理心跳消息异常: " + e.getMessage());
            e.printStackTrace();

            // 默认回复PONG确保连接不中断
            SocketMessage errorResponse = request.createResponse("PONG");
            errorResponse.setType(MessageType.HEARTBEAT);
            return errorResponse;
        }
    }

    /**
     * 注册客户端信息
     */
    private void registerClient(String source, MessageType messageType) {
        this.clientId = source;

        // 根据消息类型判断客户端类型
        if (messageType == MessageType.TERMINAL_REGISTER) {
            this.clientType = "terminal";
        } else if (messageType == MessageType.SOURCE_REGISTER) { // ✅ 新增票源注册处理
            this.clientType = "source";
        } else if (messageType.name().startsWith("TERMINAL_")) {
            this.clientType = "terminal";
        } else if (messageType.name().startsWith("SOURCE_")) {
            this.clientType = "source";
        } else {
            this.clientType = "unknown";
        }

        // 注册到服务器
        if (ticketServer != null && clientId != null) {
            ticketServer.registerClientHandler(clientId, this);
        }

        System.out.println("📋 注册客户端: " + getClientInfo());
    }

    /**
     * 发送消息到客户端
     */
    public boolean sendMessage(SocketMessage message) {
        if (!isConnected.get() || writer == null) {
            return false;
        }

        try {
            String messageJson = JsonUtils.toJson(message);
            writer.println(messageJson);

            // 记录发送流水
            logMessage("发送", message);

            return true;

        } catch (Exception e) {
            System.err.println("❌ 发送消息失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 发送错误响应
     */
    private void sendErrorResponse(String errorMessage) {
        SocketMessage errorResponse = new SocketMessage(
                MessageType.ERROR_RESPONSE,
                errorMessage
        );
        sendMessage(errorResponse);
    }

    /**
     * 更新最后活动时间
     */
    private void updateLastActivity() {
        this.lastHeartbeat = LocalDateTime.now();
    }

    /**
     * 关闭连接并清理资源
     */
    public void close() {
        isRunning.set(false);
        isConnected.set(false);

        try {
            if (reader != null) {
                reader.close();
                reader = null;
            }
            if (writer != null) {
                writer.close();
                writer = null;
            }
            if (clientSocket != null && !clientSocket.isClosed()) {
                clientSocket.close();
            }

            System.out.println("🔴 关闭客户端连接: " + getClientInfo());

            // 从服务器注册表中注销
            if (clientId != null && ticketServer != null) {
                ticketServer.unregisterClientHandler(clientId);
            }

        } catch (IOException e) {
            System.err.println("❌ 关闭客户端连接时发生错误: " + e.getMessage());
        }
    }


    /**
     * 记录消息流水（调试用）
     */
    private void logMessage(String direction, SocketMessage message) {
        if (com.bupt.ticket.core.config.CoreConfig.Development.LOG_MESSAGE_FLOW) {
            System.out.println(String.format(
                    "📨 %s [%s] %s -> %s: %s",
                    direction,
                    clientId != null ? clientId : "unknown",
                    message.getSource() != null ? message.getSource() : "unknown",
                    message.getDestination() != null ? message.getDestination() : "unknown",
                    message.getType()
            ));
        }
    }

    /**
     * 获取客户端信息
     */
    private String getClientInfo() {
        return String.format(
                "ID:%s, Type:%s, Addr:%s:%d, Connected:%s",
                clientId != null ? clientId : "unknown",
                clientType != null ? clientType : "unknown",
                clientSocket.getInetAddress().getHostAddress(),
                clientSocket.getPort(),
                connectTime.toString()
        );
    }

    // ==================== 状态查询方法 ====================

    public boolean isConnected() {
        return isConnected.get() &&
                !clientSocket.isClosed() &&
                clientSocket.isConnected();
    }

    public String getClientId() {
        return clientId;
    }

    public String getClientType() {
        return clientType;
    }

    public LocalDateTime getConnectTime() {
        return connectTime;
    }

    public LocalDateTime getLastHeartbeat() {
        return lastHeartbeat;
    }

    public boolean isHeartbeatTimeout() {
        if (lastHeartbeat == null) return true;
        return LocalDateTime.now().minusSeconds(60).isAfter(lastHeartbeat);
    }

    /**
     * 获取连接状态摘要
     */
    public String getStatusSummary() {
        return String.format(
                "ClientHandler[ID:%s, Type:%s, Connected:%s, Running:%s, LastActive:%s]",
                clientId, clientType, isConnected.get(), isRunning.get(),
                lastHeartbeat != null ? lastHeartbeat.toString() : "never"
        );
    }
}