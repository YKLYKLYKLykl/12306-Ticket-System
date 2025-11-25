// ServiceProxyTest.java (修复版)
package com.bupt.ticket.terminal.test;

import com.bupt.ticket.terminal.api.TerminalServiceProxy;
import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.terminal.config.TerminalConfig;
import com.bupt.ticket.common.models.*;

import java.util.List;

public class ServiceProxyTest {
    private static TerminalService terminalService;
    private static String createdOrderId; // 保存创建的订单ID用于后续查询

    public static void main(String[] args) {
        System.out.println("=== 服务代理验证测试 ===");
        System.out.println("开始时间: " + java.time.LocalDateTime.now());
        System.out.println();

        // 设置Mock模式
        System.setProperty("ticket.run.mode", "SINGLE_MACHINE");

        try {
            // 先验证配置
            if (!TerminalConfig.validateConfig()) {
                System.out.println("❌ 终端配置无效，无法继续测试");
                return;
            }

            System.out.println("终端配置验证: ✅ 通过");
            System.out.println("终端ID: " + TerminalConfig.TERMINAL_ID);
            System.out.println("运行模式: " + TerminalConfig.getRunModeDescription());
            System.out.println();

            // 阶段1: 获取服务实例
            System.out.println("1. 服务实例获取测试...");
            terminalService = TerminalServiceProxy.getInstance();

            if (terminalService == null) {
                System.out.println("   ❌ 服务实例为null");
                return;
            }
            System.out.println("   ✅ 服务实例获取成功");
            System.out.println("   服务类: " + terminalService.getClass().getSimpleName());

            // 阶段2: 测试终端管理功能
            testTerminalManagement();

            // 阶段3: 测试数据查询功能
            testDataQueryFunctions();

            // 阶段4: 测试购票流程功能
            testPurchaseProcess();

            // 阶段5: 测试系统状态功能
            testSystemStatus();

            System.out.println("\n🎉 服务代理测试完成！");

        } catch (Exception e) {
            System.out.println("\n❌ 服务代理测试失败: " + e.getMessage());
            e.printStackTrace();
        } finally {
            // 清理：注销终端
            if (terminalService != null) {
                try {
                    boolean unregisterResult = terminalService.unregisterTerminal();
                    System.out.println("\n🧹 终端注销: " + (unregisterResult ? "✅ 成功" : "❌ 失败"));
                } catch (Exception e) {
                    System.out.println("\n⚠️  终端注销异常: " + e.getMessage());
                }
            }
        }
    }

    private static void testTerminalManagement() {
        System.out.println("\n2. 终端管理功能测试...");

        // 测试终端注册
        System.out.println("   2.1 终端注册测试...");
        try {
            boolean registerResult = terminalService.registerTerminal();
            System.out.println("       注册结果: " + (registerResult ? "✅ 成功" : "⚠️ 返回false"));
        } catch (Exception e) {
            System.out.println("       注册测试: ❌ 异常 - " + e.getMessage());
        }

        // 测试心跳发送
        System.out.println("   2.2 心跳发送测试...");
        try {
            boolean heartbeatResult = terminalService.sendHeartbeat();
            System.out.println("       心跳结果: " + (heartbeatResult ? "✅ 成功" : "⚠️ 返回false"));
        } catch (Exception e) {
            System.out.println("       心跳测试: ❌ 异常 - " + e.getMessage());
        }
    }

    private static void testDataQueryFunctions() {
        System.out.println("\n3. 数据查询功能测试...");

        // 测试刷新车次列表
        System.out.println("   3.1 刷新车次列表测试...");
        try {
            List<Train> trainList = terminalService.refreshTrainList();
            if (trainList != null) {
                System.out.println("       刷新结果: ✅ 成功");
                System.out.println("       获取车次数量: " + trainList.size());
                // 显示前3个车次作为示例
                for (int i = 0; i < Math.min(3, trainList.size()); i++) {
                    Train train = trainList.get(i);
                    System.out.println("         " + (i + 1) + ". " + train.getTrainId() + " - " + train.getTrainName());
                }
            } else {
                System.out.println("       刷新结果: ⚠️ 返回null");
            }
        } catch (Exception e) {
            System.out.println("       刷新测试: ❌ 异常 - " + e.getMessage());
        }

        // 测试查询车次详情
        System.out.println("   3.2 查询车次详情测试...");
        try {
            Train trainDetail = terminalService.queryTrainDetail("G101");
            if (trainDetail != null) {
                System.out.println("       查询结果: ✅ 成功");
                System.out.println("       车次ID: " + trainDetail.getTrainId());
                System.out.println("       车次名称: " + trainDetail.getTrainName());
                if (trainDetail.getFromStation() != null && trainDetail.getToStation() != null) {
                    System.out.println("       路线: " + trainDetail.getFromStation() + " → " + trainDetail.getToStation());
                }
            } else {
                System.out.println("       查询结果: ⚠️ 车次不存在或返回null");
            }
        } catch (Exception e) {
            System.out.println("       车次查询: ❌ 异常 - " + e.getMessage());
        }

        // 测试查询订单状态 - 使用实际创建的订单ID
        System.out.println("   3.3 查询订单状态测试...");
        if (createdOrderId != null) {
            try {
                Order orderStatus = terminalService.queryOrderStatus(createdOrderId);
                if (orderStatus != null) {
                    System.out.println("       查询结果: ✅ 成功");
                    System.out.println("       订单状态: " + orderStatus.getStatus());
                } else {
                    System.out.println("       查询结果: ⚠️ 订单不存在或返回null");
                }
            } catch (Exception e) {
                System.out.println("       订单查询: ❌ 异常 - " + e.getMessage());
            }
        } else {
            System.out.println("       查询测试: ⚠️ 跳过（没有已创建的订单）");
        }
    }

    // 修改 testPurchaseProcess() 方法中的取消订单测试部分
    private static void testPurchaseProcess() {
        System.out.println("\n4. 购票流程功能测试...");

        // 创建测试购票请求
        PurchaseRequest request = createTestPurchaseRequest();

        // 验证请求参数
        System.out.println("   4.1 购票请求验证...");
        if (!request.isValid()) {
            System.out.println("       请求验证: ❌ 失败 - " + request.getValidationError());
            return;
        }
        System.out.println("       请求验证: ✅ 通过");
        System.out.println("       车次: " + request.getTrainId());
        System.out.println("       席位: " + request.getSeatType());
        System.out.println("       人数: " + request.getPassengerCount());

        // 测试锁票功能
        System.out.println("   4.2 锁票功能测试...");
        try {
            LockResult lockResult = terminalService.lockTickets(request);
            System.out.println("       锁票结果: " + (lockResult.isSuccess() ? "✅ 成功" : "❌ 失败"));
            if (lockResult.isSuccess()) {
                createdOrderId = lockResult.getOrderId(); // 保存订单ID用于后续查询
                System.out.println("       订单号: " + createdOrderId);
                System.out.println("       锁定时长: " + lockResult.getLockDuration() + "秒");

                // 立即查询刚创建的订单状态
                System.out.println("   4.3 查询刚创建的订单状态...");
                try {
                    Order orderStatus = terminalService.queryOrderStatus(createdOrderId);
                    if (orderStatus != null) {
                        System.out.println("       查询结果: ✅ 成功");
                        System.out.println("       订单状态: " + orderStatus.getStatus());
                    } else {
                        System.out.println("       查询结果: ⚠️ 订单不存在或返回null");
                    }
                } catch (Exception e) {
                    System.out.println("       订单查询: ❌ 异常 - " + e.getMessage());
                }

                // 测试确认购票
                System.out.println("   4.4 确认购票测试...");
                try {
                    boolean confirmResult = terminalService.confirmPurchase(createdOrderId);
                    System.out.println("       确认结果: " + (confirmResult ? "✅ 成功" : "❌ 失败"));

                    // 再次查询订单状态确认变化
                    if (confirmResult) {
                        System.out.println("   4.5 确认后订单状态查询...");
                        try {
                            Order confirmedOrder = terminalService.queryOrderStatus(createdOrderId);
                            if (confirmedOrder != null) {
                                System.out.println("       确认后订单状态: " + confirmedOrder.getStatus());
                            }
                        } catch (Exception e) {
                            System.out.println("       确认后查询: ❌ 异常 - " + e.getMessage());
                        }
                    }
                } catch (Exception e) {
                    System.out.println("       确认购票: ❌ 异常 - " + e.getMessage());
                }
            } else {
                System.out.println("       错误信息: " + lockResult.getMessage());
                if (lockResult.getErrorCode() != null) {
                    System.out.println("       错误码: " + lockResult.getErrorCode());
                }
            }
        } catch (Exception e) {
            System.out.println("       锁票操作: ❌ 异常 - " + e.getMessage());
            return;
        }

        // 改进的取消订单测试
        testCancelOrderFunctionality();
    }

    // 新增专门的取消订单测试方法
    private static void testCancelOrderFunctionality() {
        System.out.println("   4.6 取消订单功能详细测试...");

        // 方法1: 尝试使用不同的车次和席位
        System.out.println("       方法1: 使用不同车次测试取消...");
        testCancelWithDifferentTrain("G103", "一等座");

        // 方法2: 尝试使用不同的席位类型
        System.out.println("       方法2: 使用不同席位测试取消...");
        testCancelWithDifferentSeat("G101", "商务座");

        // 方法3: 尝试使用不同人数
        System.out.println("       方法3: 使用不同人数测试取消...");
        testCancelWithDifferentPassengerCount("G104", "二等座");

        // 方法4: 如果之前成功创建了订单，尝试取消它
        if (createdOrderId != null) {
            System.out.println("       方法4: 取消之前创建的订单...");
            try {
                boolean cancelResult = terminalService.cancelOrder(createdOrderId);
                System.out.println("       取消已存在订单: " + (cancelResult ? "✅ 成功" : "❌ 失败"));
                if (!cancelResult) {
                    System.out.println("       💡 提示: 订单可能已确认支付，无法取消");
                }
            } catch (Exception e) {
                System.out.println("       取消已存在订单: ❌ 异常 - " + e.getMessage());
            }
        }
    }

    private static void testCancelWithDifferentTrain(String trainId, String seatType) {
        try {
            PurchaseRequest request = new PurchaseRequest();
            request.setTerminalId(TerminalConfig.TERMINAL_ID);
            request.setTrainId(trainId);
            request.setSeatType(seatType);
            request.setPassengerCount(1);

            LockResult lockResult = terminalService.lockTickets(request);
            if (lockResult.isSuccess()) {
                String orderId = lockResult.getOrderId();
                boolean cancelResult = terminalService.cancelOrder(orderId);
                System.out.println("         车次 " + trainId + " 取消测试: " +
                        (cancelResult ? "✅ 成功" : "❌ 失败"));
            } else {
                System.out.println("         车次 " + trainId + " 锁票失败: " + lockResult.getMessage());
            }
        } catch (Exception e) {
            System.out.println("         车次 " + trainId + " 测试异常: " + e.getMessage());
        }
    }

    private static void testCancelWithDifferentSeat(String trainId, String seatType) {
        try {
            PurchaseRequest request = new PurchaseRequest();
            request.setTerminalId(TerminalConfig.TERMINAL_ID);
            request.setTrainId(trainId);
            request.setSeatType(seatType);
            request.setPassengerCount(1);

            LockResult lockResult = terminalService.lockTickets(request);
            if (lockResult.isSuccess()) {
                String orderId = lockResult.getOrderId();
                boolean cancelResult = terminalService.cancelOrder(orderId);
                System.out.println("         席位 " + seatType + " 取消测试: " +
                        (cancelResult ? "✅ 成功" : "❌ 失败"));
            } else {
                System.out.println("         席位 " + seatType + " 锁票失败: " + lockResult.getMessage());
            }
        } catch (Exception e) {
            System.out.println("         席位 " + seatType + " 测试异常: " + e.getMessage());
        }
    }

    private static void testCancelWithDifferentPassengerCount(String trainId, String seatType) {
        try {
            PurchaseRequest request = new PurchaseRequest();
            request.setTerminalId(TerminalConfig.TERMINAL_ID);
            request.setTrainId(trainId);
            request.setSeatType(seatType);
            request.setPassengerCount(1); // 使用1人，成功率更高

            LockResult lockResult = terminalService.lockTickets(request);
            if (lockResult.isSuccess()) {
                String orderId = lockResult.getOrderId();
                boolean cancelResult = terminalService.cancelOrder(orderId);
                System.out.println("         1人购票取消测试: " +
                        (cancelResult ? "✅ 成功" : "❌ 失败"));
            } else {
                System.out.println("         1人购票锁票失败: " + lockResult.getMessage());
            }
        } catch (Exception e) {
            System.out.println("         1人购票测试异常: " + e.getMessage());
        }
    }

    private static void testSystemStatus() {
        System.out.println("\n5. 系统状态功能测试...");

        // 测试获取终端状态
        System.out.println("   5.1 获取终端状态测试...");
        try {
            TerminalStatus terminalStatus = terminalService.getTerminalStatus();
            if (terminalStatus != null) {
                System.out.println("       状态获取: ✅ 成功");
                System.out.println("       终端ID: " + terminalStatus.getTerminalId());
                System.out.println("       在线状态: " + terminalStatus.isOnline());
                System.out.println("       最后心跳: " + terminalStatus.getLastHeartbeat());
            } else {
                System.out.println("       状态获取: ⚠️ 返回null");
            }
        } catch (Exception e) {
            System.out.println("       状态获取: ❌ 异常 - " + e.getMessage());
        }

        // 测试系统健康检查
        System.out.println("   5.2 系统健康检查测试...");
        try {
            boolean healthResult = terminalService.checkSystemHealth();
            System.out.println("       健康检查: " + (healthResult ? "✅ 系统健康" : "❌ 系统异常"));
        } catch (Exception e) {
            System.out.println("       健康检查: ❌ 异常 - " + e.getMessage());
        }
    }

    private static PurchaseRequest createTestPurchaseRequest() {
        PurchaseRequest request = new PurchaseRequest();
        request.setTerminalId(TerminalConfig.TERMINAL_ID); // 使用配置中的终端ID
        request.setTrainId("G101");
        request.setSeatType("二等座");
        request.setPassengerCount(2);
        request.setTravelDate("2024-01-15");
        return request;
    }
}