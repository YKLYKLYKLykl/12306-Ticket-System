package com.bupt.ticket.common.config;

/**
 * 应用配置类 - 统一管理业务规则和参数
 */
public class AppConfig {

    // Socket通信配置
    public static class Socket {
        public static final int CORE_PORT = 8888;
        public static final String DEFAULT_CORE_HOST = "localhost";
        public static final int TIMEOUT_MS = 5000;
        public static final int HEARTBEAT_INTERVAL = 30000; // 30秒心跳
    }

    // 业务规则配置 - 严格遵循PDF要求
    public static class Business {
        public static final int MAX_TICKETS_PER_TRAIN = 200;    // 单列车0-200张
        public static final int MIN_PASSENGERS = 1;            // 最小购票人数
        public static final int MAX_PASSENGERS = 5;            // 最大购票人数
        public static final int LOCK_TIMEOUT_SECONDS = 60;     // 1分钟锁票超时
        public static final int UI_REFRESH_INTERVAL = 3;       // 3秒UI刷新周期

        // =============== 【新增】往返票配置 ===============
        public static final int ROUND_TRIP_LOCK_TIMEOUT = 90;  // 往返票锁定时长90秒
        public static final boolean ROUND_TRIP_ENABLED = true; // 是否启用往返票功能
    }

    // 系统配置
    public static class System {
        public static final int MAX_CONCURRENT_CONNECTIONS = 100;
        public static final int SOCKET_BUFFER_SIZE = 8192;
    }
}