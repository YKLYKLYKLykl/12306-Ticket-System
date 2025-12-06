package com.bupt.ticket.core.config;

import com.bupt.ticket.common.config.AppConfig;

/**
 * 票务系统核心模块专用配置
 * 扩展Common配置，提供核心系统特有参数
 */
public class CoreConfig {

    // 服务器配置
    public static class Server {
        public static final int MAX_CLIENTS = AppConfig.System.MAX_CONCURRENT_CONNECTIONS; // 最大客户端连接数
        public static final int SOCKET_BACKLOG = 50; // Socket连接队列长度
        public static final boolean USE_VIRTUAL_THREADS = true; // 启用JDK 21虚拟线程
        public static final int VIRTUAL_THREAD_POOL_SIZE = 200; // 虚拟线程池大小
    }

    // 并发控制配置
    public static class Concurrency {
        public static final int ORDER_QUEUE_CAPACITY = 1000; // 订单处理队列容量
        public static final int TICKET_LOCK_CLEANUP_INTERVAL = 30; // 锁票清理间隔(秒)
        public static final int MAX_CONCURRENT_ORDERS = 50; // 最大并发订单数
    }

    // 状态机配置
    public static class StateMachine {
        public static final int STATE_CHECK_INTERVAL = 5; // 状态检查间隔(秒)
        public static final int MAX_RETRY_ATTEMPTS = 3; // 最大重试次数
        public static final int RETRY_DELAY_MS = 1000; // 重试延迟(毫秒)
    }

    // 数据存储配置
    public static class Storage {
        public static final String ORDER_DATA_FILE = "data/orders.dat";
        public static final String TICKET_DATA_FILE = "data/tickets.dat";
        public static final String TERMINAL_DATA_FILE = "data/terminals.dat";
        public static final boolean AUTO_SAVE = true; // 自动保存数据
        public static final int AUTO_SAVE_INTERVAL = 60; // 自动保存间隔(秒)
    }

    // 监控配置
    public static class Monitoring {
        public static final int METRICS_UPDATE_INTERVAL = 3; // 指标更新间隔(秒) - 对齐UI刷新
        public static final boolean ENABLE_PERFORMANCE_METRICS = true; // 启用性能监控
        public static final int SLOW_OPERATION_THRESHOLD = 5000; // 慢操作阈值(毫秒)
    }

    // 业务规则增强配置
    public static class BusinessRules {
        // 继承Common配置并添加核心系统特有规则
        public static final boolean ENABLE_OVERBOOKING_PROTECTION = true; // 启用超售保护
        public static final int SEAT_ALLOCATION_TIMEOUT = 10; // 座位分配超时(秒)
        public static final boolean VALIDATE_PASSENGER_DUPLICATES = true; // 验证乘客重复购票
    }

    // 网络通信增强配置
    public static class Network {
        public static final int HEARTBEAT_TIMEOUT = 60; // 心跳超时(秒)
        public static final int RECONNECT_ATTEMPTS = 3; // 重连尝试次数
        public static final int RECONNECT_DELAY = 5000; // 重连延迟(毫秒)
        public static final boolean ENABLE_COMPRESSION = false; // 启用消息压缩
    }

    // 调试和开发配置
    public static class Development {
        public static final boolean ENABLE_DEBUG_LOGGING = true; // 启用调试日志
        public static final boolean LOG_MESSAGE_FLOW = true; // 记录消息流
        public static final boolean SIMULATE_NETWORK_DELAY = false; // 模拟网络延迟
        public static final int SIMULATED_DELAY_MS = 100; // 模拟延迟(毫秒)
    }

    /**
     * 获取完整的配置信息（用于系统启动日志）
     */
    public static String getConfigSummary() {
        return String.format(
                "Core System Configuration:\n" +
                        "  Server: %d max clients, virtual threads: %b\n" +
                        "  Business: %d-%d passengers, %d sec lock timeout\n" +
                        "  Concurrency: %d order queue, %d max concurrent orders\n" +
                        "  Monitoring: %d sec refresh interval\n" +
                        "  Storage: auto-save %b (%d sec interval)",
                Server.MAX_CLIENTS,
                Server.USE_VIRTUAL_THREADS,
                AppConfig.Business.MIN_PASSENGERS,
                AppConfig.Business.MAX_PASSENGERS,
                AppConfig.Business.LOCK_TIMEOUT_SECONDS,
                Concurrency.ORDER_QUEUE_CAPACITY,
                Concurrency.MAX_CONCURRENT_ORDERS,
                Monitoring.METRICS_UPDATE_INTERVAL,
                Storage.AUTO_SAVE,
                Storage.AUTO_SAVE_INTERVAL
        );
    }

    /**
     * 验证核心配置的完整性
     */
    public static boolean validateConfiguration() {
        try {
            // 验证端口配置
            if (AppConfig.Socket.CORE_PORT <= 0 || AppConfig.Socket.CORE_PORT > 65535) {
                throw new IllegalArgumentException("Invalid core port: " + AppConfig.Socket.CORE_PORT);
            }

            // 验证业务规则
            if (AppConfig.Business.MIN_PASSENGERS >= AppConfig.Business.MAX_PASSENGERS) {
                throw new IllegalArgumentException("Invalid passenger range");
            }

            // 验证并发配置
            if (Concurrency.ORDER_QUEUE_CAPACITY <= 0) {
                throw new IllegalArgumentException("Invalid order queue capacity");
            }

            return true;
        } catch (Exception e) {
            System.err.println("Configuration validation failed: " + e.getMessage());
            return false;
        }
    }

    // 在CoreConfig.java中添加测试配置
    public static class Testing {
        public static final boolean ENABLE_TEST_LOGGING = true;
        public static final int TEST_TIMEOUT_SECONDS = 30;
    }
}