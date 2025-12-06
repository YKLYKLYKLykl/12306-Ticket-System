package com.bupt.ticket.terminal.api;

import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.common.config.NetworkConfig;

/**
 * 终端服务代理工厂 - 重构版本
 * 职责：根据配置返回适当的 TerminalService 实现
 * - Mock模式：返回 MockTerminalService
 * - 真实模式：返回 TerminalServiceSocketProxy
 */
public class TerminalServiceProxy {
    private static TerminalService instance;

    /**
     * 获取终端服务实例
     * 根据配置自动选择 Mock 或 Socket 代理实现
     */
    public static TerminalService getInstance() {
        if (instance == null) {
            reload();
        }
        return instance;
    }

    /**
     * 重新加载服务实例
     * 用于配置变更时动态切换实现
     */
    public static void reload() {
        // 清理旧实例（如果存在）
        if (instance != null) {
            shutdownOldInstance();
        }

        // 根据运行模式创建新实例
        if (NetworkConfig.useMock()) {
            instance = new MockTerminalService();
            System.out.println("🎭 终端服务模式: Mock终端服务（单机开发）");
        } else {
            instance = new TerminalServiceSocketProxy();
            System.out.println("🔗 终端服务模式: Socket代理服务（多机部署）");
            System.out.println("📍 连接目标: " + NetworkConfig.getCoreServerHost() + ":" + NetworkConfig.getCoreServerPort());
        }
    }

    /**
     * 优雅关闭当前服务实例
     */
    public static void shutdown() {
        if (instance != null) {
            shutdownOldInstance();
            instance = null;
            System.out.println("🔌 终端服务代理工厂已关闭");
        }
    }

    /**
     * 关闭旧实例的专用方法
     */
    private static void shutdownOldInstance() {
        try {
            // 如果是Socket代理，调用其shutdown方法释放资源
            if (instance instanceof TerminalServiceSocketProxy) {
                ((TerminalServiceSocketProxy) instance).shutdown();
            }
            // 如果是Mock服务，调用unregisterTerminal清理资源
            else if (instance instanceof MockTerminalService) {
                instance.unregisterTerminal();
            }
        } catch (Exception e) {
            System.err.println("⚠️ 关闭旧实例时发生错误: " + e.getMessage());
        }
    }

    /**
     * 强制重新创建服务实例
     * 用于网络配置变更后的重新连接
     */
    public static void forceReconnect() {
        System.out.println("🔄 强制重新连接终端服务...");
        shutdown();
        reload();
    }

    /**
     * 获取当前服务实例的运行模式信息
     */
    public static String getServiceInfo() {
        if (instance == null) {
            return "服务未初始化";
        }

        if (instance instanceof MockTerminalService) {
            return "Mock终端服务（单机模式）";
        } else if (instance instanceof TerminalServiceSocketProxy) {
            return "Socket代理服务（多机模式）";
        } else {
            return "未知服务类型: " + instance.getClass().getSimpleName();
        }
    }

    /**
     * 检查服务健康状态
     */
    public static boolean isHealthy() {
        if (instance == null) {
            return false;
        }

        try {
            return instance.checkSystemHealth();
        } catch (Exception e) {
            System.err.println("❌ 服务健康检查失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 获取当前运行模式
     */
    public static String getCurrentMode() {
        return NetworkConfig.useMock() ? "SINGLE_MACHINE" : "MULTI_MACHINE";
    }
}