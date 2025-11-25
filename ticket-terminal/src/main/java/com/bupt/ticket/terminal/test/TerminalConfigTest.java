// TerminalConfigTest.java
package com.bupt.ticket.terminal.test;

import com.bupt.ticket.terminal.config.TerminalConfig;

public class TerminalConfigTest {
    public static void main(String[] args) {
        System.out.println("=== 终端配置验证测试 ===");
        System.out.println("开始时间: " + java.time.LocalDateTime.now());
        System.out.println();

        try {
            // 阶段1: 基础配置验证
            testBasicConfiguration();

            // 阶段2: 网络配置验证
            testNetworkConfiguration();

            // 阶段3: 业务参数验证
            testBusinessConfiguration();

            // 阶段4: 配置完整性验证
            testConfigurationValidation();

            System.out.println("\n🎉 终端配置测试完成！");

        } catch (Exception e) {
            System.out.println("\n❌ 配置测试失败: " + e.getMessage());
            e.printStackTrace();
            provideTroubleshootingTips(e);
        }
    }

    private static void testBasicConfiguration() {
        System.out.println("1. 基础配置验证...");

        try {
            // 测试终端ID生成
            System.out.println("   终端ID: " + TerminalConfig.TERMINAL_ID);
            System.out.println("   ✅ 终端ID生成成功");

            // 测试终端类型
            System.out.println("   终端类型: " + TerminalConfig.TERMINAL_TYPE);
            System.out.println("   终端类型描述: " + TerminalConfig.TERMINAL_TYPE.getDescription());
            System.out.println("   ✅ 终端类型配置成功");

            // 测试运行模式
            boolean useMock = TerminalConfig.useMockMode();
            String runModeDesc = TerminalConfig.getRunModeDescription();
            System.out.println("   使用Mock模式: " + useMock);
            System.out.println("   运行模式描述: " + runModeDesc);
            System.out.println("   ✅ 运行模式配置成功");

        } catch (Exception e) {
            System.out.println("   ❌ 基础配置异常: " + e.getMessage());
            throw new RuntimeException("基础配置测试失败", e);
        }
    }

    private static void testNetworkConfiguration() {
        System.out.println("\n2. 网络配置验证...");

        try {
            // 测试服务器配置
            String coreHost = TerminalConfig.getCoreServerHost();
            int corePort = TerminalConfig.getCoreServerPort();

            System.out.println("   核心服务器主机: " + coreHost);
            System.out.println("   核心服务器端口: " + corePort);

            // 验证端口范围
            if (corePort > 0 && corePort <= 65535) {
                System.out.println("   ✅ 端口配置有效");
            } else {
                System.out.println("   ⚠️  端口配置可能无效: " + corePort);
            }

            // 验证主机配置
            if (coreHost != null && !coreHost.trim().isEmpty()) {
                System.out.println("   ✅ 主机配置有效");
            } else {
                System.out.println("   ⚠️  主机配置可能无效");
            }

        } catch (Exception e) {
            System.out.println("   ❌ 网络配置异常: " + e.getMessage());
        }
    }

    private static void testBusinessConfiguration() {
        System.out.println("\n3. 业务参数验证...");

        try {
            // 测试购票人数限制
            int minPassengers = TerminalConfig.getMinPassengers();
            int maxPassengers = TerminalConfig.getMaxPassengers();

            System.out.println("   最小购票人数: " + minPassengers);
            System.out.println("   最大购票人数: " + maxPassengers);

            if (minPassengers >= 1 && maxPassengers >= minPassengers) {
                System.out.println("   ✅ 购票人数限制配置有效");
            } else {
                System.out.println("   ⚠️  购票人数限制配置可能无效");
            }

            // 测试锁票超时
            int lockTimeout = TerminalConfig.getLockTimeoutSeconds();
            System.out.println("   锁票超时时间: " + lockTimeout + "秒");
            if (lockTimeout > 0) {
                System.out.println("   ✅ 锁票超时配置有效");
            } else {
                System.out.println("   ⚠️  锁票超时配置可能无效");
            }

            // 测试心跳间隔
            int heartbeatInterval = TerminalConfig.getHeartbeatInterval();
            System.out.println("   心跳间隔: " + heartbeatInterval + "毫秒");
            if (heartbeatInterval > 0) {
                System.out.println("   ✅ 心跳间隔配置有效");
            } else {
                System.out.println("   ⚠️  心跳间隔配置可能无效");
            }

        } catch (Exception e) {
            System.out.println("   ❌ 业务参数异常: " + e.getMessage());
        }
    }

    private static void testConfigurationValidation() {
        System.out.println("\n4. 配置完整性验证...");

        try {
            boolean isValid = TerminalConfig.validateConfig();
            System.out.println("   配置验证结果: " + (isValid ? "✅ 通过" : "❌ 失败"));

            if (isValid) {
                System.out.println("   ✅ 所有必需配置项均有效");
            } else {
                System.out.println("   💡 请检查以下配置项:");
                System.out.println("      - TERMINAL_ID 不能为空");
                System.out.println("      - TERMINAL_TYPE 不能为null");
                System.out.println("      - 核心服务器主机和端口必须有效");
            }

        } catch (Exception e) {
            System.out.println("   ❌ 配置验证异常: " + e.getMessage());
        }
    }

    private static void provideTroubleshootingTips(Exception e) {
        System.out.println("\n🔧 故障排除建议:");

        if (e.getMessage().contains("TerminalType") || e.getMessage().contains("ordinal")) {
            System.out.println("1. 静态初始化顺序问题检测到");
            System.out.println("   💡 建议检查静态变量初始化顺序");
            System.out.println("   💡 确保 TERMINAL_TYPE 在 generateTerminalId() 之前初始化");
        }

        System.out.println("2. 检查依赖的配置类:");
        System.out.println("   - NetworkConfig.java 是否存在且可访问");
        System.out.println("   - AppConfig.java 是否存在且可访问");
        System.out.println("   - 确认这些类没有类似的静态初始化问题");

        System.out.println("3. 编译和清理建议:");
        System.out.println("   - 执行 Maven → Clean");
        System.out.println("   - 执行 Maven → Reimport");
        System.out.println("   - 执行 Build → Rebuild Project");
    }
}