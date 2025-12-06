// TerminalConfig.java (修复版)
package com.bupt.ticket.terminal.config;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.config.NetworkConfig;

import java.util.Random;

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
        TERMINAL_ID = generateRandomTerminalId(TERMINAL_TYPE);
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
    public static String generateRandomTerminalId(TerminalType type) {
        String prefix = getTerminalTypePrefix(type);
        Random random = new Random();
        int randomNum = random.nextInt(900) + 100; // 100-999
        return String.format("%s_%03d", prefix, randomNum);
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

    // ==================== 动态配置方法 ====================

    /**
     * 动态终端配置 - 支持多终端运行
     */
    public static class DynamicConfig {
        private static String customTerminalId = null;
        private static TerminalType customTerminalType = null;

        /**
         * 设置自定义终端ID（用于多终端运行）
         */
        public static void setCustomTerminalId(String terminalId) {
            customTerminalId = terminalId;
            System.out.println("🔄 设置自定义终端ID: " + terminalId);
        }

        /**
         * 设置自定义终端类型（用于多终端运行）
         */
        public static void setCustomTerminalType(TerminalType terminalType) {
            customTerminalType = terminalType;
            System.out.println("🔄 设置自定义终端类型: " + terminalType);
        }

        /**
         * 获取动态终端ID
         */
        public static String getDynamicTerminalId() {
            if (customTerminalId != null) {
                return customTerminalId;
            }

            // 从系统属性获取
            String fromProperty = System.getProperty("ticket.terminal.id");
            if (fromProperty != null && !fromProperty.trim().isEmpty()) {
                return fromProperty;
            }

            // 默认生成
            return TERMINAL_ID;
        }

        /**
         * 获取动态终端类型
         */
        public static TerminalType getDynamicTerminalType() {
            if (customTerminalType != null) {
                return customTerminalType;
            }

            // 从系统属性获取
            String fromProperty = System.getProperty("ticket.terminal.type");
            if (fromProperty != null) {
                try {
                    return TerminalType.valueOf(fromProperty.toUpperCase());
                } catch (IllegalArgumentException e) {
                    System.err.println("❌ 无效的终端类型: " + fromProperty + "，使用默认值");
                }
            }

            return TERMINAL_TYPE;
        }

        /**
         * 重置动态配置（用于测试）
         */
        public static void reset() {
            customTerminalId = null;
            customTerminalType = null;
        }
    }

    /**
     * 获取动态终端ID（多终端运行使用）
     */
    public static String getDynamicTerminalId() {
        return DynamicConfig.getDynamicTerminalId();
    }

    /**
     * 获取动态终端类型（多终端运行使用）
     */
    public static TerminalType getDynamicTerminalType() {
        return DynamicConfig.getDynamicTerminalType();
    }
}