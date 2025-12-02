package com.bupt.ticket.core.socket;

import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.utils.JsonUtils;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class ClientHandler implements Runnable {

    private final Socket clientSocket;
    private final TicketServiceSocketAdapter socketAdapter;

    public ClientHandler(Socket socket, TicketServiceSocketAdapter adapter) {
        this.clientSocket = socket;
        this.socketAdapter = adapter;
    }

    @Override
    public void run() {
        try (
                BufferedReader in = new BufferedReader(
                        new InputStreamReader(clientSocket.getInputStream(), StandardCharsets.UTF_8));
                // autoFlush = true 极其重要，否则数据会卡在缓冲区
                PrintWriter out = new PrintWriter(
                        new OutputStreamWriter(clientSocket.getOutputStream(), StandardCharsets.UTF_8), true)
        ) {
            String inputLine;
            while ((inputLine = in.readLine()) != null) {
                // 收到消息
                if (inputLine.trim().isEmpty()) continue;

                SocketMessage response = null;
                try {
                    // 1. 解析
                    SocketMessage request = JsonUtils.fromJson(inputLine, SocketMessage.class);

                    if (request != null) {
                        // 2. 业务处理
                        response = socketAdapter.handleMessage(request);
                        // 回填 RequestID
                        response.setRequestId(request.getRequestId());
                    } else {
                        response = createErrorResponse("无效的消息格式");
                    }
                } catch (Exception e) {
                    // 3. 【关键】捕获所有业务异常，防止服务端崩溃导致客户端超时
                    System.err.println("❌ 业务处理异常: " + e.getMessage());
                    e.printStackTrace();
                    response = createErrorResponse("服务端处理异常: " + e.getMessage());
                }

                // 4. 发送响应 (确保是单行 JSON)
                String responseJson = JsonUtils.toJson(response);
                // println 会自动追加换行符，配合 autoFlush=true 立即发送
                out.println(responseJson);
            }
        } catch (IOException e) {
            // 客户端断开连接是正常的
            System.out.println("🔌 客户端断开: " + clientSocket.getRemoteSocketAddress());
        } finally {
            try {
                if (clientSocket != null && !clientSocket.isClosed()) clientSocket.close();
            } catch (IOException e) {}
        }
    }

    private SocketMessage createErrorResponse(String msg) {
        Map<String, Object> err = new HashMap<>();
        err.put("errorMessage", msg);
        err.put("errorCode", ErrorCode.SYSTEM_ERROR.name());
        return new SocketMessage(MessageType.ERROR_RESPONSE, err);
    }
}