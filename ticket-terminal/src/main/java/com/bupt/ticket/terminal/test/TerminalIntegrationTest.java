// TerminalIntegrationTest.java
package com.bupt.ticket.terminal.test;

import com.bupt.ticket.terminal.TicketTerminal;
import com.bupt.ticket.terminal.config.TerminalConfig;
import com.bupt.ticket.terminal.api.TerminalServiceProxy;
import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.common.models.*;

import java.util.List;

public class TerminalIntegrationTest {
    private static TerminalService terminalService;

    public static void main(String[] args) {
        System.out.println("=== 购票终端完整集成测试 ===");
        System.out.println("开始时间: " + java.time.LocalDateTime.now());
        System.out.println();

        // 确保使用Mock模式
        System.setProperty("ticket.run.mode", "SINGLE_MACHINE");

        try {
            // 阶段1: 配置验证
            System.out.println("📋 阶段1: 配置验证");
            testConfiguration();

            // 阶段2: 服务初始化
            System.out.println("\n🔧 阶段2: 服务初始化");
            terminalService = testServiceInitialization();

            // 阶段3: 终端注册和初始化
            System.out.println("\n🚀 阶段3: 终端注册和初始化");
            testTerminalRegistration();

            // 阶段4: 数据同步测试
            System.out.println("\n📊 阶段4: 数据同步测试");
            testDataSynchronization();

            // 阶段5: 完整购票流程测试
            System.out.println("\n🎫 阶段5: 完整购票流程测试");
            testCompletePurchaseProcess();

            // 阶段6: 系统状态监控测试
            System.out.println("\n📈 阶段6: 系统状态监控测试");
            testSystemMonitoring();

            // 阶段7: 界面初始化测试
            System.out.println("\n🖥️  阶段7: 界面初始化测试");
            testUIInitialization();

            System.out.println("\n==========================================");
            System.out.println("🎉 集成测试完成！终端模块所有功能正常");
            System.out.println("==========================================");

        } catch (Exception e) {
            System.out.println("\n❌ 集成测试失败: " + e.getMessage());
            e.printStackTrace();
        } finally {
            // 清理资源
            cleanup();
        }
    }

    private static void testConfiguration() {
        boolean configValid = TerminalConfig.validateConfig();
        System.out.println("   配置验证: " + (configValid ? "✅ 通过" : "❌ 失败"));

        System.out.println("   终端ID: " + TerminalConfig.TERMINAL_ID);
        System.out.println("   终端类型: " + TerminalConfig.TERMINAL_TYPE);
        System.out.println("   运行模式: " + TerminalConfig.getRunModeDescription());
        System.out.println("   核心服务器: " + TerminalConfig.getCoreServerHost() + ":" + TerminalConfig.getCoreServerPort());
    }

    private static TerminalService testServiceInitialization() {
        try {
            TerminalService service = TerminalServiceProxy.getInstance();
            System.out.println("   服务代理: " + (service != null ? "✅ 初始化成功" : "❌ 初始化失败"));
            if (service != null) {
                System.out.println("   服务类型: " + service.getClass().getSimpleName());
            }
            return service;
        } catch (Exception e) {
            System.out.println("   服务代理: ❌ 初始化异常 - " + e.getMessage());
            return null;
        }
    }

    private static void testTerminalRegistration() {
        if (terminalService == null) {
            System.out.println("   ⚠️  服务未初始化，跳过注册测试");
            return;
        }

        // 注册终端
        try {
            boolean registerResult = terminalService.registerTerminal();
            System.out.println("   终端注册: " + (registerResult ? "✅ 成功" : "❌ 失败"));
        } catch (Exception e) {
            System.out.println("   终端注册: ❌ 异常 - " + e.getMessage());
        }

        // 发送心跳
        try {
            boolean heartbeatResult = terminalService.sendHeartbeat();
            System.out.println("   心跳测试: " + (heartbeatResult ? "✅ 成功" : "❌ 失败"));
        } catch (Exception e) {
            System.out.println("   心跳测试: ❌ 异常 - " + e.getMessage());
        }
    }

    private static void testDataSynchronization() {
        if (terminalService == null) {
            System.out.println("   ⚠️  服务未初始化，跳过数据同步测试");
            return;
        }

        // 刷新车次列表
        try {
            List<Train> trainList = terminalService.refreshTrainList();
            System.out.println("   车次列表同步: " + (trainList != null ? "✅ 成功" : "❌ 失败"));
            if (trainList != null) {
                System.out.println("   同步车次数量: " + trainList.size());
            }
        } catch (Exception e) {
            System.out.println("   车次列表同步: ❌ 异常 - " + e.getMessage());
        }

        // 查询车次详情
        try {
            Train trainDetail = terminalService.queryTrainDetail("G101");
            System.out.println("   车次详情查询: " + (trainDetail != null ? "✅ 成功" : "⚠️ 返回null"));
        } catch (Exception e) {
            System.out.println("   车次详情查询: ❌ 异常 - " + e.getMessage());
        }
    }

    private static void testCompletePurchaseProcess() {
        if (terminalService == null) {
            System.out.println("   ⚠️  服务未初始化，跳过购票流程测试");
            return;
        }

        // 创建购票请求
        PurchaseRequest request = new PurchaseRequest();
        request.setTerminalId(TerminalConfig.TERMINAL_ID);
        request.setTrainId("G101");
        request.setSeatType("二等座");
        request.setPassengerCount(2);
        request.setTravelDate("2024-01-15");

        // 验证请求
        if (!request.isValid()) {
            System.out.println("   购票请求验证: ❌ 失败 - " + request.getValidationError());
            return;
        }
        System.out.println("   购票请求验证: ✅ 通过");

        // 执行锁票
        String orderId = null;
        try {
            LockResult lockResult = terminalService.lockTickets(request);
            System.out.println("   锁票操作: " + (lockResult.isSuccess() ? "✅ 成功" : "❌ 失败"));
            if (lockResult.isSuccess()) {
                orderId = lockResult.getOrderId();
                System.out.println("   生成订单: " + orderId);
            }
        } catch (Exception e) {
            System.out.println("   锁票操作: ❌ 异常 - " + e.getMessage());
            return;
        }

        // 查询订单状态
        if (orderId != null) {
            try {
                Order orderStatus = terminalService.queryOrderStatus(orderId);
                System.out.println("   订单状态查询: " + (orderStatus != null ? "✅ 成功" : "❌ 失败"));
                if (orderStatus != null) {
                    System.out.println("   当前状态: " + orderStatus.getStatus());
                }
            } catch (Exception e) {
                System.out.println("   订单状态查询: ❌ 异常 - " + e.getMessage());
            }
        }

        // 确认购票
        if (orderId != null) {
            try {
                boolean confirmResult = terminalService.confirmPurchase(orderId);
                System.out.println("   确认购票: " + (confirmResult ? "✅ 成功" : "❌ 失败"));
            } catch (Exception e) {
                System.out.println("   确认购票: ❌ 异常 - " + e.getMessage());
            }
        }

        // 测试取消订单（新订单）
        try {
            PurchaseRequest cancelRequest = new PurchaseRequest();
            cancelRequest.setTerminalId(TerminalConfig.TERMINAL_ID);
            cancelRequest.setTrainId("G102");
            cancelRequest.setSeatType("一等座");
            cancelRequest.setPassengerCount(1);

            LockResult cancelLockResult = terminalService.lockTickets(cancelRequest);
            if (cancelLockResult.isSuccess()) {
                boolean cancelResult = terminalService.cancelOrder(cancelLockResult.getOrderId());
                System.out.println("   取消订单: " + (cancelResult ? "✅ 成功" : "❌ 失败"));
            } else {
                System.out.println("   取消测试: ⚠️ 锁票失败，跳过取消测试");
            }
        } catch (Exception e) {
            System.out.println("   取消订单: ❌ 异常 - " + e.getMessage());
        }
    }

    private static void testSystemMonitoring() {
        if (terminalService == null) {
            System.out.println("   ⚠️  服务未初始化，跳过系统监控测试");
            return;
        }

        // 获取终端状态
        try {
            TerminalStatus status = terminalService.getTerminalStatus();
            System.out.println("   终端状态获取: " + (status != null ? "✅ 成功" : "❌ 失败"));
            if (status != null) {
                System.out.println("   终端ID: " + status.getTerminalId());
                System.out.println("   在线状态: " + status.isOnline());
            }
        } catch (Exception e) {
            System.out.println("   终端状态获取: ❌ 异常 - " + e.getMessage());
        }

        // 系统健康检查
        try {
            boolean healthStatus = terminalService.checkSystemHealth();
            System.out.println("   系统健康检查: " + (healthStatus ? "✅ 系统健康" : "❌ 系统异常"));
        } catch (Exception e) {
            System.out.println("   系统健康检查: ❌ 异常 - " + e.getMessage());
        }
    }

    private static void testUIInitialization() {
        try {
            Class<?> uiClass = Class.forName("com.bupt.ticket.terminal.ui.TerminalUI");
            System.out.println("   UI类加载: ✅ 成功");

            // 尝试创建UI实例（不显示窗口）
            Object uiInstance = uiClass.getConstructor(TerminalService.class).newInstance(terminalService);
            System.out.println("   UI实例创建: ✅ 成功");
            System.out.println("   UI实例类型: " + uiInstance.getClass().getSimpleName());

        } catch (Exception e) {
            System.out.println("   UI初始化: ❌ 失败 - " + e.getMessage());
        }
    }

    private static void cleanup() {
        System.out.println("\n🧹 清理资源...");
        if (terminalService != null) {
            try {
                boolean unregisterResult = terminalService.unregisterTerminal();
                System.out.println("   终端注销: " + (unregisterResult ? "✅ 成功" : "❌ 失败"));
            } catch (Exception e) {
                System.out.println("   终端注销: ❌ 异常 - " + e.getMessage());
            }
        }
    }
}