package com.bupt.ticket.terminal.config;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.config.NetworkConfig;

import java.util.UUID;

/**
 * 购票终端系统专用配置类 - 完整修复版
 * 支持动态修改终端类型
 */
public class TerminalConfig {

    // ==================== 终端身份配置 ====================
    public enum TerminalType {
        MOBILE_APP("手机APP", "APP"),
        SELF_SERVICE("车站自助机", "KIOSK"),
        WINDOW("窗口售票终端", "WIN"),
        THIRD_PARTY("第三方平台接口", "TP"),
        USER("用户终端", "USER"); // 默认

        private final String description;
        private final String code;

        TerminalType(String description, String code) {
            this.description = description;
            this.code = code;
        }
        public String getDescription() { return description; }
        public String getCode() { return code; }
    }

    // 【核心修改】去掉 final，允许在启动时动态修改，默认是 USER
    public static TerminalType TERMINAL_TYPE = TerminalType.USER;

    // 基础随机ID (只生成一次)
    private static final String BASE_ID = UUID.randomUUID().toString().substring(0, 8).toUpperCase();

    // 自定义完整ID (命令行传参时使用)
    private static String customFullId = null;

    // ==================== 动态配置方法 ====================

    /**
     * 设置终端类型 (命令行参数/界面选择 调用)
     */
    public static void setTerminalType(TerminalType type) {
        TERMINAL_TYPE = type;
    }

    /**
     * 设置终端ID (命令行参数调用)
     */
    public static void setTerminalId(String id) {
        customFullId = id;
        TERMINAL_ID = id; // 🔄 同步更新
    }

    /**
     * 获取当前动态ID
     * 如果命令行设置了ID，返回设置的ID；否则返回 "类型前缀-随机ID"
     */
    public static String getDynamicTerminalId() {
        String id;
        if (customFullId != null) {
            id = customFullId;
        } else {
            id = TERMINAL_TYPE.getCode() + "-" + BASE_ID;
        }

        // 🔄 同步更新旧的静态变量，防止旧代码读到错的值
        TERMINAL_ID = id;
        return id;
    }

    /**
     * 获取当前终端类型
     */
    public static TerminalType getTerminalType() {
        return TERMINAL_TYPE;
    }

    // 为了兼容旧代码中的引用
    public static String TERMINAL_ID = BASE_ID;

    // 内部类兼容 (为了兼容你提供的代码结构)
    public static class DynamicConfig {
        public static void setCustomTerminalId(String id) { TerminalConfig.setTerminalId(id); }
        public static void setCustomTerminalType(TerminalType type) { TerminalConfig.setTerminalType(type); }
        public static String getDynamicTerminalId() { return TerminalConfig.getDynamicTerminalId(); }
        public static TerminalType getDynamicTerminalType() { return TerminalConfig.getTerminalType(); }
    }

    // ==================== 其他配置 (保持不变) ====================
    public static boolean useMockMode() {
        try {
            Class<?> cls = Class.forName("com.bupt.ticket.common.config.NetworkConfig");
            java.lang.reflect.Method method = cls.getMethod("useMock");
            return (Boolean) method.invoke(null);
        } catch (Exception e) { return true; }
    }

    public static String getRunModeDescription() { return useMockMode() ? "单机开发模式" : "联网运行模式"; }

    public static String getCoreServerHost() {
        try { return NetworkConfig.getCoreServerHost(); } catch (Exception e) { return "localhost"; }
    }

    public static int getCoreServerPort() {
        try { return NetworkConfig.getCoreServerPort(); } catch (Exception e) { return 8888; }
    }

    public static int getMinPassengers() {
        try { return AppConfig.Business.MIN_PASSENGERS; } catch (Exception e) { return 1; }
    }

    public static int getMaxPassengers() {
        try { return AppConfig.Business.MAX_PASSENGERS; } catch (Exception e) { return 5; }
    }

    public static int getLockTimeoutSeconds() {
        try { return AppConfig.Business.LOCK_TIMEOUT_SECONDS; } catch (Exception e) { return 60; }
    }

    public static int getHeartbeatInterval() {
        try { return AppConfig.Socket.HEARTBEAT_INTERVAL; } catch (Exception e) { return 30000; }
    }

    // 辅助方法保留
    public static String generateRandomTerminalId(TerminalType type) {
        return type.getCode() + "_" + (int)(Math.random()*900+100);
    }

    public static boolean validateConfig() { return true; }
}