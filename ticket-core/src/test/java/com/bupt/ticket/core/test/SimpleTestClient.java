package com.bupt.ticket.core.test;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;

import java.io.*;
import java.net.Socket;
import java.util.HashMap;
import java.util.Map;

/**
 * 简单测试客户端 - 模拟购票终端或票源系统
 */
public class SimpleTestClient {
    private Socket socket;
    private BufferedReader reader;
    private PrintWriter writer;

    public boolean connect() {
        try {
            socket = new Socket("localhost", AppConfig.Socket.CORE_PORT);
            socket.setSoTimeout(5000);

            reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream()), true);

            System.out.println("🟢 客户端连接成功: " + socket.getLocalPort());
            return true;

        } catch (Exception e) {
            System.err.println("❌ 客户端连接失败: " + e.getMessage());
            return false;
        }
    }

    public SocketMessage sendMessage(SocketMessage message) {
        try {
            String requestJson = JsonUtils.toJson(message);
            System.out.println("📤 发送消息: " + message.getType());

            writer.println(requestJson);

            String responseJson = reader.readLine();
            if (responseJson != null) {
                SocketMessage response = JsonUtils.fromJson(responseJson, SocketMessage.class);
                System.out.println("📥 收到响应: " + response.getType());
                return response;
            }

        } catch (Exception e) {
            System.err.println("❌ 消息发送失败: " + e.getMessage());
        }
        return null;
    }

    public void disconnect() {
        try {
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (socket != null) socket.close();
            System.out.println("🔴 客户端断开连接");
        } catch (Exception e) {
            System.err.println("❌ 断开连接时发生错误: " + e.getMessage());
        }
    }

    /**
     * 测试心跳消息
     */
    public static void testHeartbeat() {
        System.out.println("\n=== 测试2: 心跳消息 ===");
        SimpleTestClient client = new SimpleTestClient();

        if (client.connect()) {
            try {
                SocketMessage heartbeat = new SocketMessage(MessageType.HEARTBEAT, "ping");
                heartbeat.setSource("test-client-001");
                heartbeat.setDestination("ticket-core");

                SocketMessage response = client.sendMessage(heartbeat);
                if (response != null && response.getType() == MessageType.HEARTBEAT) {
                    System.out.println("✅ 心跳测试通过");
                } else {
                    System.out.println("❌ 心跳测试失败");
                }

            } finally {
                client.disconnect();
            }
        }
    }

    /**
     * 测试查询车次列表
     */
    public static void testQueryTrainList() {
        System.out.println("\n=== 测试3: 查询车次列表 ===");
        SimpleTestClient client = new SimpleTestClient();

        if (client.connect()) {
            try {
                SocketMessage query = new SocketMessage(MessageType.QUERY_TRAIN_LIST, null);
                query.setSource("test-terminal-001");
                query.setDestination("ticket-core");

                SocketMessage response = client.sendMessage(query);
                if (response != null && !response.isError()) {
                    System.out.println("✅ 查询车次列表测试通过");
                    Object data = response.getData();
                    System.out.println("📋 返回数据: " + (data != null ? data.getClass().getSimpleName() : "null"));
                } else {
                    System.out.println("❌ 查询车次列表测试失败");
                }

            } finally {
                client.disconnect();
            }
        }
    }
}