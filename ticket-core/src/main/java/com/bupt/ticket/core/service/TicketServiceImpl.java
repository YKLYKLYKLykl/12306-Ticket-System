package com.bupt.ticket.core.service;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.constants.TestMode;
import com.bupt.ticket.core.manager.TicketManager;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.exception.TicketSystemException;
import com.bupt.ticket.core.config.CoreConfig;

import java.util.ArrayList;
import java.util.List;

/**
 * 票务服务实现类
 * 负责调用 TicketManager 执行具体业务，并处理异常和日志
 */
public class TicketServiceImpl implements TicketService {

    private final TicketManager ticketManager;

    public TicketServiceImpl() {
        // 获取单例实例
        this.ticketManager = TicketManager.getInstance();
        // 确保管理器已启动（开启处理线程和超时检查）
        this.ticketManager.start();
    }

    // ==================== 车次管理 ====================

    @Override
    public void addOrUpdateTrain(Train train) throws TicketSystemException {
        long startTime = System.currentTimeMillis();
        try {
            validateTrain(train);
            logServiceCall("addOrUpdateTrain", "trainId=" + train.getTrainId());

            ticketManager.addOrUpdateTrain(train);

            logServiceSuccess("addOrUpdateTrain", System.currentTimeMillis() - startTime);
        } catch (Exception e) {
            logServiceError("addOrUpdateTrain", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "添加车次失败: " + e.getMessage());
        }
    }

    @Override
    public Train getTrainInventory(String trainId) {
        if (trainId == null) return null;
        return ticketManager.getTrainInventory(trainId);
    }

    @Override
    public List<Train> getAllTrains() {
        try {
            List<Train> trains = ticketManager.getAllTrains();
            if (trains == null) return new ArrayList<>();
            return trains;
        } catch (Exception e) {
            logServiceError("getAllTrains", e);
            return new ArrayList<>();
        }
    }

    @Override
    public boolean hasAvailableSeats(String trainId, String seatType, int count) throws TicketSystemException {
        try {
            return ticketManager.hasAvailableSeats(trainId, seatType, count);
        } catch (Exception e) {
            logServiceError("hasAvailableSeats", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "检查余票失败");
        }
    }

    // ==================== 购票流程 ====================

    @Override
    public boolean submitPurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        try {
            validatePurchaseRequest(request);
            return ticketManager.submitPurchaseRequest(request);
        } catch (Exception e) {
            logServiceError("submitPurchaseRequest", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "提交请求失败");
        }
    }

    @Override
    public LockResult processLockRequest(PurchaseRequest request) throws TicketSystemException {
        long startTime = System.currentTimeMillis();
        try {
            validatePurchaseRequest(request);

            // 获取模式
            com.bupt.ticket.common.constants.TestMode mode = request.getTestMode();
            if (mode == null) mode = com.bupt.ticket.common.constants.TestMode.NORMAL;

            // 调试日志：证明代码跑到了这里
            System.out.println("🚦 [路由调度] 收到请求，模式: " + mode + " | 线程: " + Thread.currentThread().getName());

            LockResult result;

            // ✅ 核心路由逻辑
            switch (mode) {
                case UNSAFE_OVERSOLD:
                    System.out.println("👉 路由 -> 进入【超售演示】模式");
                    if (request.isRoundTrip()) {
                        System.out.println("⚠️ 往返票不支持超售演示，转为安全模式");
                        result = ticketManager.processRoundTripLockRequestSafe(request);
                    } else {
                        result = ticketManager.processLockRequestUnsafe(request);
                    }
                    break;

                case UNSAFE_CONFLICT:
                    System.out.println("👉 路由 -> 进入【座位冲突】模式");
                    if (request.isRoundTrip()) {
                        System.out.println("⚠️ 往返票不支持冲突演示，转为安全模式");
                        result = ticketManager.processRoundTripLockRequestSafe(request);
                    } else {
                        result = ticketManager.processLockRequestConflict(request);
                    }
                    break;

                case DEADLOCK:
                    System.out.println("👉 路由 -> 进入【死锁演示】模式");
                    if (request.isRoundTrip()) {
                        System.out.println("⚠️ 往返票死锁演示（故意制造死锁）");
                        result = ticketManager.processRoundTripDeadlockDemo(request);
                    } else {
                        result = ticketManager.processLockRequestDeadlock(request);
                    }
                    break;

                case NORMAL:
                default:
                    System.out.println("👉 路由 -> 进入【正常安全】模式");
                    // 在NORMAL模式下，自动识别往返票并使用安全方案
                    if (request.isRoundTrip()) {
                        System.out.println("🎯 识别为往返票，使用一致性顺序锁安全方案");
                        result = ticketManager.processRoundTripLockRequestSafe(request);
                    } else {
                        result = ticketManager.processSingleTripLockRequest(request); // 原有单程票逻辑
                    }
                    break;
            }


            if (result.isSuccess()) {
                logServiceSuccess("processLockRequest", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("processLockRequest", result.getMessage());
            }
            return result;
        } catch (Exception e) {
            logServiceError("processLockRequest", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "锁票异常: " + e.getMessage());
        }
    }

    @Override
    public boolean confirmPayment(String orderId) throws TicketSystemException {
        try {
            if (orderId == null) throw new TicketSystemException(ErrorCode.INVALID_PARAMETER, "订单号为空");

            // 处理往返票订单（以RT-开头）
            if (orderId.startsWith("RT-")) {
                return confirmRoundTripPayment(orderId);
            }

            // 单程票原有逻辑
            boolean success = ticketManager.confirmPayment(orderId);
            if (!success) logServiceWarning("confirmPayment", "支付确认失败: " + orderId);
            return success;
        } catch (Exception e) {
            logServiceError("confirmPayment", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "支付确认异常");
        }
    }

    /**
     * 确认往返票支付
     */
    private boolean confirmRoundTripPayment(String orderId) {
        System.out.println("💰 确认往返票支付: " + orderId);
        // 这里可以扩展往返票支付逻辑
        // 目前暂时复用单程票逻辑
        return ticketManager.confirmPayment(orderId);
    }

    @Override
    public boolean cancelOrder(String orderId) throws TicketSystemException {
        try {
            if (orderId == null) return false;

            // 处理往返票订单
            if (orderId.startsWith("RT-")) {
                System.out.println("🗑️ 取消往返票订单: " + orderId);
                // 这里需要特殊处理往返票取消，释放两个车次的资源
            }

            return ticketManager.cancelOrder(orderId);
        } catch (Exception e) {
            logServiceError("cancelOrder", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "取消订单异常");
        }
    }


    // ==================== 查询与监控 ====================

    @Override
    public Order queryOrderStatus(String orderId) {
        return ticketManager.queryOrderStatus(orderId);
    }

    @Override
    public String getServiceStatus() {
        String baseStatus = ticketManager.getManagerStatus();
        String roundTripStatus = AppConfig.Business.ROUND_TRIP_ENABLED ? "✅ 往返票功能已启用" : "❌ 往返票功能未启用";
        return baseStatus + " | " + roundTripStatus;
    }

    // ==================== 验证与日志辅助 ====================

    private void validateTrain(Train train) throws TicketSystemException {
        if (train == null || train.getTrainId() == null)
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次信息无效");
    }

    private void validatePurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        if (request == null || !request.isValid())
            throw new TicketSystemException(ErrorCode.INVALID_PARAMETER, "购票请求参数无效");

        // 往返票额外验证
        if (request.isRoundTrip() && !AppConfig.Business.ROUND_TRIP_ENABLED) {
            throw new TicketSystemException(ErrorCode.ROUND_TRIP_NOT_ENABLED, "往返票功能未启用");
        }
    }

    private void logServiceCall(String method, String params) {
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING)
            System.out.println("Service Call: " + method + " [" + params + "]");
    }

    private void logServiceSuccess(String method, long time) {
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING)
            System.out.println("Service Success: " + method + " (" + time + "ms)");
    }

    private void logServiceWarning(String method, String msg) {
        System.out.println("Service Warning: " + method + " - " + msg);
    }

    private void logServiceError(String method, Exception e) {
        System.err.println("Service Error: " + method + " - " + e.getMessage());
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) e.printStackTrace();
    }

    @Override
    public List<com.bupt.ticket.core.socket.ClientHandler> getConnectedClients() {
        // 直接从 Server 获取实时连接列表
        return com.bupt.ticket.core.socket.TicketServer.getAllClients();
    }
}