package com.bupt.ticket.core.service;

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
            logServiceCall("processLockRequest",
                    "train=" + request.getTrainId() + ", seat=" + request.getSeatLabel());

            // 调用 Manager 执行锁票（包含选座算法）
            LockResult result = ticketManager.processLockRequest(request);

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
            boolean success = ticketManager.confirmPayment(orderId);
            if (!success) logServiceWarning("confirmPayment", "支付确认失败: " + orderId);
            return success;
        } catch (Exception e) {
            logServiceError("confirmPayment", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "支付确认异常");
        }
    }

    @Override
    public boolean cancelOrder(String orderId) throws TicketSystemException {
        try {
            if (orderId == null) return false;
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
        return ticketManager.getManagerStatus();
    }

    // ==================== 验证与日志辅助 ====================

    private void validateTrain(Train train) throws TicketSystemException {
        if (train == null || train.getTrainId() == null)
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次信息无效");
    }

    private void validatePurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        if (request == null || !request.isValid())
            throw new TicketSystemException(ErrorCode.INVALID_PARAMETER, "购票请求参数无效");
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
}