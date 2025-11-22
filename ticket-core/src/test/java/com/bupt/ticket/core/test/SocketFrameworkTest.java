package com.bupt.ticket.core.test;

import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.core.socket.TicketServer;
import com.bupt.ticket.core.socket.TicketServiceSocketAdapter;

import java.util.HashMap;
import java.util.Map;

/**
 * Socket框架测试主类
 */
public class SocketFrameworkTest {

    public static void main(String[] args) {
        System.out.println("🚀 开始Socket框架测试...");

        // 测试基础服务器启动
        testServerStartup();

        // 测试客户端连接
        testClientConnection();

        // 测试消息协议
        testMessageProtocol();

        System.out.println("✅ 所有测试完成！");
    }

    private static void testServerStartup() {
        System.out.println("\n=== 测试1: 服务器启动 ===");
        try {
            TicketServiceSocketAdapter adapter = new TicketServiceSocketAdapter();
            TicketServer server = new TicketServer(adapter);

            // 在单独线程中启动服务器，避免阻塞主线程
            Thread serverThread = new Thread(() -> {
                System.out.println("🟢 启动服务器线程...");
                server.start();
            });
            serverThread.setDaemon(true); // 设置为守护线程，主线程结束时自动退出
            serverThread.start();

            // 等待服务器启动
            Thread.sleep(2000);

            // 检查服务器状态
            TicketServer.ServerStatus status = server.getServerStatus();
            System.out.println("📊 服务器状态: " + status);

            if (status.isRunning) {
                System.out.println("✅ 服务器启动测试通过");
            } else {
                System.out.println("❌ 服务器启动测试失败");
            }

            // 让服务器运行一段时间进行后续测试
            Thread.sleep(3000);

        } catch (Exception e) {
            System.err.println("❌ 服务器启动测试异常: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void testClientConnection() {
        System.out.println("\n=== 测试客户端连接 ===");

        // 测试心跳
        SimpleTestClient.testHeartbeat();

        // 测试车次查询
        SimpleTestClient.testQueryTrainList();

        // 测试锁票请求
        testLockTicketRequest();
    }

    private static void testLockTicketRequest() {
        System.out.println("\n=== 测试4: 锁票请求 ===");
        SimpleTestClient client = new SimpleTestClient();

        if (client.connect()) {
            try {
                // 构建购票请求
                Map<String, Object> purchaseData = new HashMap<>();
                purchaseData.put("terminalId", "test-terminal-001");
                purchaseData.put("trainId", "G101");
                purchaseData.put("seatType", "二等座");
                purchaseData.put("passengerCount", 2);
                purchaseData.put("travelDate", "2024-01-15");

                SocketMessage lockRequest = new SocketMessage(MessageType.LOCK_TICKET_REQUEST, purchaseData);
                lockRequest.setSource("test-terminal-001");
                lockRequest.setDestination("ticket-core");

                SocketMessage response = client.sendMessage(lockRequest);
                if (response != null && !response.isError()) {
                    System.out.println("✅ 锁票请求测试通过");
                    Object data = response.getData();
                    System.out.println("🎫 锁票结果: " + data);
                } else {
                    System.out.println("❌ 锁票请求测试失败");
                    if (response != null) {
                        System.out.println("错误信息: " + response.getData());
                    }
                }

            } finally {
                client.disconnect();
            }
        }
    }

    private static void testMessageProtocol() {
        System.out.println("\n=== 测试5: 消息协议完整性 ===");

        // 测试各种消息类型
        testMultipleMessageTypes();
        testErrorHandling();
    }

    private static void testMultipleMessageTypes() {
        System.out.println("\n--- 测试多种消息类型 ---");
        SimpleTestClient client = new SimpleTestClient();

        if (client.connect()) {
            try {
                // 测试终端注册
                SocketMessage registerMsg = new SocketMessage(MessageType.TERMINAL_REGISTER, "test-terminal-002");
                registerMsg.setSource("test-terminal-002");
                SocketMessage registerResponse = client.sendMessage(registerMsg);
                System.out.println("📝 终端注册: " + (registerResponse != null && !registerResponse.isError() ? "✅" : "❌"));

                // 测试订单状态查询
                SocketMessage statusMsg = new SocketMessage(MessageType.QUERY_ORDER_STATUS, "MOCK_ORDER_001");
                statusMsg.setSource("test-terminal-002");
                SocketMessage statusResponse = client.sendMessage(statusMsg);
                System.out.println("📋 订单查询: " + (statusResponse != null && !statusResponse.isError() ? "✅" : "❌"));

                // 测试刷新票务信息
                SocketMessage refreshMsg = new SocketMessage(MessageType.REFRESH_TICKET_INFO, null);
                refreshMsg.setSource("test-terminal-002");
                SocketMessage refreshResponse = client.sendMessage(refreshMsg);
                System.out.println("🔄 刷新票务: " + (refreshResponse != null && !refreshResponse.isError() ? "✅" : "❌"));

            } finally {
                client.disconnect();
            }
        }
    }

    private static void testErrorHandling() {
        System.out.println("\n--- 测试错误处理 ---");
        SimpleTestClient client = new SimpleTestClient();

        if (client.connect()) {
            try {
                // 测试无效消息类型
                SocketMessage invalidMsg = new SocketMessage(null, "无效数据");
                invalidMsg.setSource("test-client");
                SocketMessage response = client.sendMessage(invalidMsg);

                if (response != null && response.isError()) {
                    System.out.println("✅ 错误处理测试通过 - 正确返回错误响应");
                } else {
                    System.out.println("❌ 错误处理测试失败 - 未返回错误响应");
                }

            } finally {
                client.disconnect();
            }
        }
    }
}