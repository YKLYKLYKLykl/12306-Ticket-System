package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.ErrorCode;

import java.io.*;
import java.net.Socket;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 客户端连接处理器 - 长连接版本
 */
public class ClientHandler implements Runnable {
    private final Socket clientSocket;
    private final TicketServiceSocketAdapter serviceAdapter;
    private final TicketServer ticketServer;
    private BufferedReader reader;
    private PrintWriter writer;

    private final AtomicBoolean isConnected = new AtomicBoolean(false);
    private final AtomicBoolean isRunning = new AtomicBoolean(false);

    private String clientId;
    private String clientType;
    private LocalDateTime connectTime;
    private LocalDateTime lastHeartbeat;

    public ClientHandler(Socket clientSocket, TicketServiceSocketAdapter serviceAdapter, TicketServer ticketServer) {
        this.clientSocket = clientSocket;
        this.serviceAdapter = serviceAdapter;
        this.ticketServer = ticketServer;
        this.connectTime = LocalDateTime.now();
    }

    @Override
    public void run() {
        if (!initializeConnection()) return;

        isRunning.set(true);
        System.out.println("🟢 开始处理客户端连接: " + getClientInfo());

        try {
            // 主消息处理循环，持续读取消息直到连接断开
            while (isRunning.get() && isConnected.get()) {
                String messageJson = readMessage();
                if (messageJson == null) break;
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
            clientSocket.setSoTimeout(AppConfig.Socket.TIMEOUT_MS);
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
            // 先检查是否有数据可读
            if (reader.ready()) {
                String messageJson = reader.readLine();
                if (messageJson == null) {
                    System.out.println("📭 客户端关闭连接: " + getClientInfo());
                    return null;
                }
                updateLastActivity();
                return messageJson;
            }
            return ""; // 没有数据，返回空字符串
        } catch (java.net.SocketTimeoutException e) {
            return ""; // 超时正常，继续等待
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
            // 空消息或心跳间隔，直接返回
            return;
        }

        try {
            System.out.println("📥 收到原始消息: " + messageJson); // 调试日志

            SocketMessage request = JsonUtils.safeFromJson(messageJson, SocketMessage.class);
            if (request == null) {
                System.err.println("❌ JSON反序列化失败，消息格式错误: " + messageJson);
                sendErrorResponse("无效的消息格式");
                return;
            }

            System.out.println("✅ 解析后消息: type=" + request.getType() +
                    ", source=" + request.getSource());

            // 心跳消息特殊处理
            if (request.isHeartbeat()) {
                SocketMessage heartbeatResponse = handleHeartbeat(request);
                if (heartbeatResponse != null) {
                    sendMessage(heartbeatResponse);
                }
                return;
            }

            // ✨ 关键修改：如果是注册消息，优先处理元数据解析
            if (request.getType() == MessageType.TERMINAL_REGISTER ||
                    request.getType() == MessageType.SOURCE_REGISTER) {

                // 解析 data 字段里的元数据
                String specificType = null;
                try {
                    // 1. 尝试解析 data 为 Map
                    Map<String, Object> metadata = null;
                    Object dataObj = request.getData();

                    if (dataObj instanceof String) {
                        metadata = JsonUtils.safeFromJson((String) dataObj, new com.fasterxml.jackson.core.type.TypeReference<>() {
                        });
                    } else if (dataObj instanceof Map) {
                        metadata = (Map<String, Object>) dataObj;
                    }

                    // 2. 提取具体类型
                    if (metadata != null) {
                        // 优先找 "type" (手动握手包)
                        if (metadata.containsKey("type")) {
                            specificType = String.valueOf(metadata.get("type"));
                        }
                        // ✨ 修复：兼容 TerminalStatus 对象中的 "terminalType"
                        else if (metadata.containsKey("terminalType")) {
                            specificType = String.valueOf(metadata.get("terminalType"));
                        }
                    }
                } catch (Exception e) {
                    System.out.println("⚠️ 解析注册元数据失败: " + e.getMessage());
                }

                // 使用解析出的具体类型进行注册
                registerClient(request.getSource(), request.getType(), specificType);

            } else if (clientId == null && request.getSource() != null) {
                // 非注册消息，但还没 ID，使用旧逻辑注册
                registerClient(request.getSource(), request.getType(), null);
            }

            // 路由到业务适配器处理
            SocketMessage response = serviceAdapter.handleMessage(request);
            if (response != null) {
                sendMessage(response);
            } else {
                // 确保总是有响应，即使是空响应
                sendMessage(request.createResponse("OK"));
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
            System.out.println("💓 收到心跳消息，来源: " + request.getSource());

            // 简化处理：直接返回成功响应
            SocketMessage response = new SocketMessage(
                    MessageType.HEARTBEAT,
                    "OK",  // 固定响应内容
                    "ticket-core",
                    request.getSource()
            );

            System.out.println("💓 心跳响应已创建");
            return response;

        } catch (Exception e) {
            System.err.println("❌ 处理心跳消息异常: " + e.getMessage());
            return new SocketMessage(
                    MessageType.HEARTBEAT,
                    "ERROR",
                    "ticket-core",
                    request.getSource()
            );
        }
    }

    /**
     * 注册客户端信息
     */
    private void registerClient(String source, MessageType messageType, String specificType) {
        // 如果 ID 变了，先注销旧的
        if (this.clientId != null && !this.clientId.equals(source)) {
            if (ticketServer != null) ticketServer.unregisterClientHandler(this.clientId);
        }

        this.clientId = source;

        // 确定最终类型
        if (specificType != null && !specificType.isEmpty()) {
            this.clientType = specificType; // ✅ 使用终端传来的具体类型 (如 MOBILE_APP)
        } else {
            // 降级逻辑
            if (messageType == MessageType.TERMINAL_REGISTER) {
                this.clientType = "TERMINAL (Generic)";
            } else if (messageType == MessageType.SOURCE_REGISTER) {
                this.clientType = "SOURCE_SYSTEM";
            } else {
                this.clientType = "UNKNOWN";
            }
        }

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
            System.out.println("❌ 发送消息失败：连接已关闭或writer为null");
            return false;
        }

        try {
            String messageJson = JsonUtils.toJson(message);
            System.out.println("📤 发送消息到客户端 " + clientId + ": " + message.getType() +
                    ", 长度: " + messageJson.length());

            // 关键修复：确保消息完整发送
            writer.print(messageJson + "\n");
            writer.flush();  // 强制立即发送

            System.out.println("✅ 消息发送成功到客户端: " + clientId);
            return true;

        } catch (Exception e) {
            System.err.println("❌ 发送消息失败: " + e.getMessage());
            e.printStackTrace();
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
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (clientSocket != null && !clientSocket.isClosed()) clientSocket.close();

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
     * 获取客户端信息
     */
    private String getClientInfo() {
        return String.format(
                "ID:%s, Type:%s, Addr:%s:%d",
                clientId != null ? clientId : "unknown",
                clientType != null ? clientType : "unknown",
                clientSocket.getInetAddress().getHostAddress(),
                clientSocket.getPort()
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
}