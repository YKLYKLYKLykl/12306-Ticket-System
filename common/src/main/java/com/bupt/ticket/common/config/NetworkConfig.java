package com.bupt.ticket.common.config;

/**
 * 网络配置类 - 支持单机/多机模式切换
 */
public class NetworkConfig {

    public enum RunMode {
        SINGLE_MACHINE,    // 单机开发模式（使用Mock）
        MULTI_MACHINE      // 多机演示模式（使用真实Socket）
    }

    // 获取当前运行模式
    public static RunMode getCurrentMode() {
//        String mode = System.getProperty("ticket.run.mode", "SINGLE_MACHINE");
        String mode = System.getProperty("ticket.run.mode", "MULTI_MACHINE");
        try {
            return RunMode.valueOf(mode.toUpperCase());
        } catch (IllegalArgumentException e) {
            return RunMode.SINGLE_MACHINE;
        }
    }

    // 获取核心服务器主机地址
    // 增强现有的主机获取方法
    public static String getCoreServerHost() {
        String host = System.getProperty("ticket.core.host");
        if (host != null) {
            return host; // 优先使用系统属性
        }
        return AppConfig.Socket.DEFAULT_CORE_HOST; // 回退到默认值
    }

    public static String getServerBindAddress() {
        return System.getProperty("ticket.server.bind.address", "0.0.0.0");
    }

    // 获取核心服务器端口
    public static int getCoreServerPort() {
        try {
            return Integer.parseInt(System.getProperty("ticket.core.port",
                    String.valueOf(AppConfig.Socket.CORE_PORT)));
        } catch (NumberFormatException e) {
            return AppConfig.Socket.CORE_PORT;
        }
    }

    // 是否使用Mock模式
    public static boolean useMock() {
        return getCurrentMode() == RunMode.SINGLE_MACHINE;
    }

    // 开发环境配置
    public static class Dev {
        public static final int MOCK_RESPONSE_DELAY_MS = 1000; // Mock响应延迟
        public static final double MOCK_SUCCESS_RATE = 0.8;    // Mock成功率
    }

        // 长连接配置
        public static class LongConnection {
            // 是否启用长连接（默认启用）
            public static boolean isEnabled() {
                return !"false".equalsIgnoreCase(
                        System.getProperty("ticket.long.connection.enabled", "true")
                );
            }

            // 心跳间隔（秒）
            public static int getHeartbeatInterval() {
                try {
                    return Integer.parseInt(
                            System.getProperty("ticket.long.connection.heartbeat", "10")
                    );
                } catch (NumberFormatException e) {
                    return 10;
                }
            }

            // 连接空闲超时（秒）
            public static int getIdleTimeout() {
                try {
                    return Integer.parseInt(
                            System.getProperty("ticket.long.connection.idle.timeout", "30")
                    );
                } catch (NumberFormatException e) {
                    return 30;
                }
            }
        }
}