package com.bupt.ticket.terminal.socket;

import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.utils.JsonUtils;

import java.io.*;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

public class TerminalServiceSocketAdapter {

    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private final String host;
    private final int port;

    // 超时设置：15秒
    private static final int TIMEOUT = 15000;
    // 重试次数
    private static final int MAX_RETRIES = 3;

    public TerminalServiceSocketAdapter() {
        this.host = NetworkConfig.getCoreServerHost();
        this.port = NetworkConfig.getCoreServerPort();
    }

    public synchronized SocketMessage sendRequest(SocketMessage request) throws Exception {
        int retry = 0;
        Exception lastException = null;

        while (retry < MAX_RETRIES) {
            try {
                ensureConnected();

                String jsonRequest = JsonUtils.toJson(request);

                // 发送请求
                out.println(jsonRequest);

                // 读取响应
                String jsonResponse = in.readLine();

                if (jsonResponse == null) {
                    throw new SocketException("连接被服务端关闭");
                }

                return JsonUtils.fromJson(jsonResponse, SocketMessage.class);

            } catch (SocketTimeoutException e) {
                System.err.println("⏰ 请求超时 (Attempt " + (retry + 1) + ")");
                lastException = e;
                closeSocket(); // 超时后必须重置连接
            } catch (IOException e) {
                System.err.println("⚠️ 网络错误: " + e.getMessage());
                lastException = e;
                closeSocket(); // IO错误重置连接
            }

            retry++;
            if (retry < MAX_RETRIES) {
                try { Thread.sleep(200); } catch (InterruptedException ignored) {}
            }
        }

        throw lastException != null ? lastException : new Exception("请求失败");
    }

    public synchronized boolean reconnect() {
        closeSocket();
        try {
            connect();
            return true;
        } catch (IOException e) {
            return false;
        }
    }

    public synchronized void disconnect() {
        closeSocket();
    }

    private void ensureConnected() throws IOException {
        if (socket == null || socket.isClosed() || !socket.isConnected()) {
            connect();
        }
    }

    private void connect() throws IOException {
        closeSocket();
        socket = new Socket(host, port);

        // 关键优化：禁用 Nagle 算法，减少小包延迟
        socket.setTcpNoDelay(true);
        // 读取超时 15秒
        socket.setSoTimeout(TIMEOUT);
        // 保持连接
        socket.setKeepAlive(true);

        out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));

        System.out.println("🔗 连接成功: " + host + ":" + port);
    }

    private void closeSocket() {
        try {
            if (in != null) in.close();
            if (out != null) out.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            // ignore
        } finally {
            in = null;
            out = null;
            socket = null;
        }
    }
}