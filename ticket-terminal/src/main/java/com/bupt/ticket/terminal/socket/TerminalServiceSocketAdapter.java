package com.bupt.ticket.terminal.socket;

import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.utils.JsonUtils;

import java.io.*;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class TerminalServiceSocketAdapter {

    // ==================== 长连接配置 ====================
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private final String host;
    private final int port;

    // 动态超时设置（长连接优化）
    private static final int INITIAL_TIMEOUT_MS = 5000;
    private static final int MIN_TIMEOUT_MS = 1000;
    private static final int MAX_TIMEOUT_MS = 10000;
    private static final int MAX_RETRIES = 2;
    private static final int KEEPALIVE_IDLE_TIME = 30; // 30秒空闲时间

    // 连接统计和健康监控
    private final AtomicInteger successCount = new AtomicInteger(0);
    private final AtomicInteger failureCount = new AtomicInteger(0);
    private volatile Instant lastSuccessTime = Instant.now();
    private volatile Instant lastFailureTime;
    private volatile int currentTimeout = INITIAL_TIMEOUT_MS;
    private volatile long lastActivityTime = System.currentTimeMillis();

    // 长连接专用锁，避免并发使用
    private final Object connectionLock = new Object();
    private volatile boolean connectionHealthy = false;

    // 虚拟线程执行器（JDK 21特性）
    private static final ExecutorService virtualThreadExecutor =
            Executors.newThreadPerTaskExecutor(Thread.ofVirtual().factory());

    // 新增：保存终端自身的配置信息
    private String terminalId;
    private String terminalType; // 如 "MOBILE_APP", "KIOSK"

    public TerminalServiceSocketAdapter() {
        this.host = NetworkConfig.getCoreServerHost();
        this.port = NetworkConfig.getCoreServerPort();
        initializeConnection(); // 启动时就建立长连接
    }

    // ==================== 长连接初始化 ====================
    private void initializeConnection() {
        System.out.println("🔗 初始化长连接...");
        try {
            connect();
            connectionHealthy = true;
            System.out.println("✅ 长连接建立成功: " + host + ":" + port);

            // 启动连接健康监控（后台线程）
            startConnectionMonitor();
        } catch (IOException e) {
            System.err.println("❌ 长连接初始化失败: " + e.getMessage());
            connectionHealthy = false;
        }
    }

    // ==================== 核心请求方法（长连接优化） ====================
    public SocketMessage sendRequest(SocketMessage request) throws Exception {
        lastActivityTime = System.currentTimeMillis();
        int retry = 0;
        Exception lastException = null;

        while (retry <= MAX_RETRIES) {
            synchronized (connectionLock) {
                try {
                    // 1. 确保连接健康（长连接无需每次都创建）
                    if (!isConnectionHealthy()) {
                        if (!reconnect()) {
                            throw new SocketException("连接不可用且重连失败");
                        }
                    }

                    // 2. 设置动态超时
                    socket.setSoTimeout(calculateDynamicTimeout(retry));

                    // 3. 发送请求（使用虚拟线程避免阻塞）
                    CompletableFuture<String> sendFuture = CompletableFuture.supplyAsync(() -> {
                        try {
                            String jsonRequest = JsonUtils.toJson(request);
                            out.println(jsonRequest);
                            return in.readLine();
                        } catch (IOException e) {
                            throw new CompletionException(e);
                        }
                    }, virtualThreadExecutor);

                    // 4. 带超时控制的响应获取
                    String jsonResponse;
                    try {
                        int timeout = calculateDynamicTimeout(retry);
                        jsonResponse = sendFuture.get(timeout, TimeUnit.MILLISECONDS);
                    } catch (TimeoutException e) {
                        sendFuture.cancel(true);
                        throw new SocketTimeoutException("请求超时 (" + currentTimeout + "ms)");
                    }

                    if (jsonResponse == null) {
                        throw new SocketException("连接被服务端关闭");
                    }

                    // 5. 成功处理
                    recordSuccess();
                    adjustTimeout(true);

                    return JsonUtils.fromJson(jsonResponse, SocketMessage.class);

                } catch (SocketTimeoutException e) {
                    System.err.println("⏰ 请求超时 (尝试 " + (retry + 1) + "/" + (MAX_RETRIES + 1) + ")");
                    lastException = e;
                    recordFailure();

                } catch (IOException e) {
                    System.err.println("⚠️ 网络错误: " + e.getMessage());
                    lastException = e;
                    recordFailure();
                    markConnectionUnhealthy(); // 标记连接不健康
                }
            }

            retry++;
            if (retry <= MAX_RETRIES) {
                // 指数退避等待
                int waitTime = (int) Math.pow(2, retry) * 100;
                System.out.println("⏳ 等待 " + waitTime + "ms 后重试...");
                try { Thread.sleep(waitTime); } catch (InterruptedException ignored) {}
            }
        }

        throw lastException != null ? lastException : new Exception("请求失败");
    }

    // ==================== 长连接健康管理 ====================
    private boolean isConnectionHealthy() {
        if (!connectionHealthy) return false;

        // 检查socket状态
        if (socket == null || socket.isClosed() || !socket.isConnected()) {
            return false;
        }

        // 检查空闲时间（超过30秒无活动）
        long idleTime = System.currentTimeMillis() - lastActivityTime;
        if (idleTime > KEEPALIVE_IDLE_TIME * 1000) {
            System.out.println("⚠️ 连接空闲 " + idleTime/1000 + " 秒，进行健康检查...");
            return testConnectionHealth();
        }

        return true;
    }

    private boolean testConnectionHealth() {
        try {
            // 发送一个简单的测试消息（0xFF紧急数据）
            socket.sendUrgentData(0xFF);
            return true;
        } catch (IOException e) {
            System.err.println("🩺 连接健康检查失败: " + e.getMessage());
            return false;
        }
    }

    private void markConnectionUnhealthy() {
        connectionHealthy = false;
        closeSocket();
    }

    private void startConnectionMonitor() {
        Thread monitorThread = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(10000); // 每10秒检查一次

                    synchronized (connectionLock) {
                        if (!isConnectionHealthy()) {
                            System.out.println("🔄 连接监控发现连接不健康，尝试恢复...");
                            reconnect();
                        }

                        // 计算并显示连接健康度
                        double healthScore = calculateHealthScore();
                        if (healthScore < 0.5) {
                            System.out.println("⚠️ 连接健康度较低: " + String.format("%.1f%%", healthScore * 100));
                        }
                    }

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        });

        monitorThread.setDaemon(true);
        monitorThread.setName("Long-Connection-Monitor");
        monitorThread.start();
        System.out.println("📊 长连接监控线程已启动");
    }

    // ==================== 连接管理方法 ====================
    private void connect() throws IOException {
        closeSocket(); // 确保先关闭旧连接

        socket = new Socket(host, port);
        socket.setTcpNoDelay(true); // 禁用Nagle算法
        socket.setSoTimeout(currentTimeout);
        socket.setKeepAlive(true); // 启用TCP KeepAlive

        out = new PrintWriter(
                new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8),
                true
        );
        in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8)
        );

        connectionHealthy = true;
        resetStatistics(); // 重置统计信息
        System.out.println("🔗 长连接已建立: " + host + ":" + port);

        // 新增：立即发送注册消息
        sendRegisterHandshake();
    }

    public synchronized boolean reconnect() {
        System.out.println("🔄 尝试重新建立长连接...");
        try {
            closeSocket();
            connect();
            return true;
        } catch (IOException e) {
            System.err.println("❌ 重连失败: " + e.getMessage());
            return false;
        }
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
            connectionHealthy = false;
        }
    }

    // ==================== 智能超时调整 ====================
    private int calculateDynamicTimeout(int retryCount) {
        // 指数退避：基础超时 * 2^重试次数，但不超过最大值
        int calculated = INITIAL_TIMEOUT_MS * (int) Math.pow(2, retryCount);
        return Math.min(Math.max(calculated, MIN_TIMEOUT_MS), MAX_TIMEOUT_MS);
    }

    private void adjustTimeout(boolean success) {
        if (success) {
            // 成功：适当减少超时时间（最低不小于最小值）
            currentTimeout = Math.max((int)(currentTimeout * 0.9), MIN_TIMEOUT_MS);
        } else {
            // 失败：适当增加超时时间（最高不超过最大值）
            currentTimeout = Math.min((int)(currentTimeout * 1.5), MAX_TIMEOUT_MS);
        }
    }

    // ==================== 健康度计算 ====================
    private void recordSuccess() {
        successCount.incrementAndGet();
        lastSuccessTime = Instant.now();
    }

    private void recordFailure() {
        failureCount.incrementAndGet();
        lastFailureTime = Instant.now();
    }

    private void resetStatistics() {
        successCount.set(0);
        failureCount.set(0);
        lastSuccessTime = Instant.now();
        lastFailureTime = null;
    }

    private double calculateHealthScore() {
        int total = successCount.get() + failureCount.get();
        if (total == 0) return 1.0;

        double successRate = (double) successCount.get() / total;

        // 考虑最近失败的时间权重
        if (lastFailureTime != null) {
            long secondsSinceFailure = Duration.between(lastFailureTime, Instant.now()).getSeconds();
            if (secondsSinceFailure < 30) { // 最近30秒内失败过
                successRate *= 0.7;
            } else if (secondsSinceFailure < 60) { // 最近1分钟内失败过
                successRate *= 0.9;
            }
        }

        return Math.max(0.0, Math.min(1.0, successRate));
    }

    // ==================== 公共方法 ====================
    public synchronized void disconnect() {
        System.out.println("🔌 关闭长连接...");
        closeSocket();

        // 关闭虚拟线程池
        virtualThreadExecutor.shutdown();
        try {
            if (!virtualThreadExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
                virtualThreadExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            virtualThreadExecutor.shutdownNow();
        }

        System.out.println("✅ 长连接已关闭");
    }

    public double getConnectionHealthScore() {
        return calculateHealthScore();
    }

    public int getCurrentTimeout() {
        return currentTimeout;
    }

    // 新增：设置终端信息的方法 (必须在 connect 之前调用，或者由构造函数传入)
    public void setTerminalInfo(String id, String type) {
        this.terminalId = id;
        this.terminalType = type;

        // 🔧 架构师新增：如果连接已经建立，立即补发握手
        if (this.connectionHealthy) {
            sendRegisterHandshake();
        }
    }

    // ✨ 新增：发送握手注册消息
    private void sendRegisterHandshake() {
        if (terminalId == null) return; // 如果还没设置ID，就不发（或者发个匿名的）

        try {
            // 构建元数据对象
            java.util.Map<String, String> metadata = new java.util.HashMap<>();
            metadata.put("type", terminalType != null ? terminalType : "UNKNOWN");
            metadata.put("version", "2.0");

            SocketMessage registerMsg = new SocketMessage(
                    com.bupt.ticket.common.constants.MessageType.TERMINAL_REGISTER,
                    JsonUtils.toJson(metadata), // 将元数据放入 data 字段
                    terminalId, // source
                    "ticket-core" // target
            );

            // 直接使用 out 发送，绕过 sendRequest 的复杂逻辑（因为这是握手）
            String json = JsonUtils.toJson(registerMsg);
            out.println(json);
            System.out.println("📤 发送身份注册消息: " + terminalId + " (" + terminalType + ")");

        } catch (Exception e) {
            System.err.println("❌ 发送注册消息失败: " + e.getMessage());
        }
    }
}