// TerminalConfig.java (修复版)
package com.bupt.ticket.terminal.config;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.config.NetworkConfig;

/**
 * 购票终端系统专用配置类 - 修复静态初始化问题
 */
public class TerminalConfig {

    // ==================== 终端身份配置 ====================
    // 修复：先定义枚举常量，再使用
    public enum TerminalType {
        MOBILE_APP("手机APP"),
        SELF_SERVICE("自助售票机"),
        WINDOW("窗口终端"),
        THIRD_PARTY("第三方平台");

        private final String description;
        TerminalType(String description) { this.description = description; }
        public String getDescription() { return description; }
    }

    // 修复：明确的默认值
    public static final TerminalType TERMINAL_TYPE = TerminalType.SELF_SERVICE;

    // 修复：使用静态初始化块确保正确顺序
    public static final String TERMINAL_ID;

    static {
        TERMINAL_ID = generateTerminalId();
    }

    // ==================== 运行模式配置 ====================
    public static boolean useMockMode() {
        try {
            Class<?> networkConfigClass = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = networkConfigClass.getMethod("useMock");
            return (Boolean) method.invoke(null);
        } catch (Exception e) {
            return true; // 默认使用Mock模式
        }
    }

    public static String getRunModeDescription() {
        return useMockMode() ? "单机开发模式" : "联网运行模式";
    }

    // ==================== 网络配置 ====================
    public static String getCoreServerHost() {
        try {
            return NetworkConfig.getCoreServerHost();
        } catch (Exception e) {
            return "localhost"; // 默认值
        }
    }

    public static int getCoreServerPort() {
        try {
            return NetworkConfig.getCoreServerPort();
        } catch (Exception e) {
            return 8888; // 默认值
        }
    }

    // ==================== 业务参数配置 ====================
    public static int getMinPassengers() {
        try {
            return AppConfig.Business.MIN_PASSENGERS;
        } catch (Exception e) {
            return 1; // 默认值
        }
    }

    public static int getMaxPassengers() {
        try {
            return AppConfig.Business.MAX_PASSENGERS;
        } catch (Exception e) {
            return 5; // 默认值
        }
    }

    public static int getLockTimeoutSeconds() {
        try {
            return AppConfig.Business.LOCK_TIMEOUT_SECONDS;
        } catch (Exception e) {
            return 60; // 默认值
        }
    }

    public static int getHeartbeatInterval() {
        try {
            return AppConfig.Socket.HEARTBEAT_INTERVAL;
        } catch (Exception e) {
            return 30000; // 默认值
        }
    }

    // ==================== 工具方法 ====================
    private static String generateTerminalId() {
        try {
            String typePrefix = getTerminalTypePrefix(TERMINAL_TYPE);
            long timestamp = System.currentTimeMillis() % 1000000;
            return String.format("%s_%06d", typePrefix, timestamp);
        } catch (Exception e) {
            // 如果生成失败，返回一个安全的默认ID
            return "TERMINAL_" + System.currentTimeMillis();
        }
    }

    private static String getTerminalTypePrefix(TerminalType type) {
        // 修复：添加null检查
        if (type == null) {
            return "UNKNOWN";
        }

        switch (type) {
            case MOBILE_APP: return "APP";
            case SELF_SERVICE: return "KIOSK";
            case WINDOW: return "WIN";
            case THIRD_PARTY: return "TP";
            default: return "TERMINAL";
        }
    }

    public static boolean validateConfig() {
        try {
            return TERMINAL_ID != null && !TERMINAL_ID.trim().isEmpty() &&
                    TERMINAL_TYPE != null &&
                    getCoreServerHost() != null && !getCoreServerHost().trim().isEmpty() &&
                    getCoreServerPort() > 0 && getCoreServerPort() <= 65535;
        } catch (Exception e) {
            return false;
        }
    }
}