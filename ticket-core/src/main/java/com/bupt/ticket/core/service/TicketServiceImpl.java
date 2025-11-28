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
 * 处理服务级别的逻辑：参数验证、异常处理、日志记录、性能监控
 */
public class TicketServiceImpl implements TicketService {

    private final TicketManager ticketManager;

    public TicketServiceImpl() {
        this.ticketManager = TicketManager.getInstance();
        this.ticketManager.start(); // 🔧 新增：启动票务管理器
    }

    // 注入Manager的构造函数，用于测试或特殊场景
    public TicketServiceImpl(TicketManager ticketManager) {
        this.ticketManager = ticketManager;
    }

    // ==================== 车次管理 ====================

    @Override
    public void addOrUpdateTrain(Train train) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateTrain(train);

            // 记录请求日志
            logServiceCall("addOrUpdateTrain", "trainId=" + train.getTrainId());

            // 调用Manager执行业务逻辑
            ticketManager.addOrUpdateTrain(train);

            // 记录成功日志
            logServiceSuccess("addOrUpdateTrain", System.currentTimeMillis() - startTime);

        } catch (IllegalArgumentException e) {
            // 参数错误
            logServiceError("addOrUpdateTrain", e);
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, e.getMessage());
        } catch (Exception e) {
            // 系统错误
            logServiceError("addOrUpdateTrain", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "添加车次失败: " + e.getMessage());
        }
    }

    @Override
    public Train getTrainInventory(String trainId) {
        try {
            // 参数验证
            if (trainId == null || trainId.trim().isEmpty()) {
                throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次ID不能为空");
            }

            // 调用Manager查询
            return ticketManager.getTrainInventory(trainId);

        } catch (Exception e) {
            logServiceError("getTrainInventory", e);
            return null;
        }
    }

    @Override
    public List<Train> getAllTrains() {
        try {
            // 🔧 修复：确保从TicketManager获取数据
            List<Train> trains = ticketManager.getAllTrains();

            // 添加调试信息
            System.out.println("🎯 TicketService获取车次数据: " + (trains != null ? trains.size() : 0) + " 个车次");

            if (trains == null || trains.isEmpty()) {
                System.out.println("⚠️ TicketManager返回空数据，检查数据同步状态");
                return new ArrayList<>(); // 返回空列表而不是null
            }

            return trains;
        } catch (Exception e) {
            logServiceError("getAllTrains", e);
            System.err.println("❌ TicketService获取车次数据异常: " + e.getMessage());
            return new ArrayList<>(); // 返回空列表而不是抛出异常
        }
    }

    @Override
    public boolean hasAvailableSeats(String trainId, String seatType, int count) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateTrainId(trainId);
            validateSeatType(seatType);
            validatePassengerCount(count);

            // 调用Manager检查余票
            boolean available = ticketManager.hasAvailableSeats(trainId, seatType, count);

            logServiceSuccess("hasAvailableSeats", System.currentTimeMillis() - startTime);
            return available;

        } catch (TicketSystemException e) {
            logServiceError("hasAvailableSeats", e);
            throw e;
        } catch (Exception e) {
            logServiceError("hasAvailableSeats", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "检查余票失败");
        }
    }

    // ==================== 购票流程 ====================

    @Override
    public boolean submitPurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validatePurchaseRequest(request);

            // 记录请求日志
            logServiceCall("submitPurchaseRequest",
                    "trainId=" + request.getTrainId() + ", seatType=" + request.getSeatType());

            // 调用Manager提交请求
            boolean result = ticketManager.submitPurchaseRequest(request);

            if (result) {
                logServiceSuccess("submitPurchaseRequest", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("submitPurchaseRequest", "请求队列已满或系统繁忙");
            }

            return result;

        } catch (TicketSystemException e) {
            logServiceError("submitPurchaseRequest", e);
            throw e;
        } catch (Exception e) {
            logServiceError("submitPurchaseRequest", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "提交购票请求失败");
        }
    }

    @Override
    public LockResult processLockRequest(PurchaseRequest request) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validatePurchaseRequest(request);

            // 记录请求日志
            logServiceCall("processLockRequest",
                    "trainId=" + request.getTrainId() + ", passengers=" + request.getPassengerCount());

            // 调用Manager处理锁票
            LockResult result = ticketManager.processLockRequest(request);

            // 记录结果日志
            if (result.isSuccess()) {
                logServiceSuccess("processLockRequest", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("processLockRequest", "锁票失败: " + result.getMessage());
            }

            return result;

        } catch (TicketSystemException e) {
            logServiceError("processLockRequest", e);
            throw e;
        } catch (Exception e) {
            logServiceError("processLockRequest", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "处理锁票请求失败");
        }
    }

    @Override
    public boolean confirmPayment(String orderId) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateOrderId(orderId);

            // 记录请求日志
            logServiceCall("confirmPayment", "orderId=" + orderId);

            // 调用Manager确认支付
            boolean result = ticketManager.confirmPayment(orderId);

            if (result) {
                logServiceSuccess("confirmPayment", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("confirmPayment", "支付确认失败，订单可能不存在或已超时");
            }

            return result;

        } catch (Exception e) {
            logServiceError("confirmPayment", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "确认支付失败");
        }
    }

    @Override
    public boolean cancelOrder(String orderId) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateOrderId(orderId);

            // 记录请求日志
            logServiceCall("cancelOrder", "orderId=" + orderId);

            // 调用Manager取消订单
            boolean result = ticketManager.cancelOrder(orderId);

            if (result) {
                logServiceSuccess("cancelOrder", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("cancelOrder", "取消订单失败，订单可能不存在或状态不正确");
            }

            return result;

        } catch (Exception e) {
            logServiceError("cancelOrder", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "取消订单失败");
        }
    }

    // ==================== 查询方法 ====================

    @Override
    public Order queryOrderStatus(String orderId) {
        try {
            // 参数验证
            if (orderId == null || orderId.trim().isEmpty()) {
                throw new TicketSystemException(ErrorCode.ORDER_NOT_FOUND, "订单ID不能为空");
            }

            return ticketManager.queryOrderStatus(orderId);

        } catch (Exception e) {
            logServiceError("queryOrderStatus", e);
            return null;
        }
    }

    @Override
    public String getServiceStatus() {
        try {
            return "TicketService Status: " + ticketManager.getManagerStatus();
        } catch (Exception e) {
            return "TicketService Status: ERROR - " + e.getMessage();
        }
    }

    // ==================== 参数验证方法 ====================

    private void validateTrain(Train train) throws TicketSystemException {
        if (train == null) {
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次信息不能为空");
        }
        if (train.getTrainId() == null || train.getTrainId().trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次ID不能为空");
        }
        if (train.getSeatInventory() == null || train.getSeatInventory().isEmpty()) {
            throw new TicketSystemException(ErrorCode.INVALID_SEAT_TYPE, "席位库存不能为空");
        }
    }

    private void validateTrainId(String trainId) throws TicketSystemException {
        if (trainId == null || trainId.trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次ID不能为空");
        }
    }

    private void validateSeatType(String seatType) throws TicketSystemException {
        if (seatType == null || seatType.trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.INVALID_SEAT_TYPE, "席位类型不能为空");
        }
    }

    private void validatePassengerCount(int count) throws TicketSystemException {
        if (count < 1 || count > 5) {
            throw new TicketSystemException(ErrorCode.INVALID_PASSENGER_COUNT,
                    "购票人数必须在1-5人之间");
        }
    }

    private void validatePurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        if (request == null) {
            throw new TicketSystemException(ErrorCode.INVALID_PASSENGER_COUNT, "购票请求不能为空");
        }

        validateTrainId(request.getTrainId());
        validateSeatType(request.getSeatType());
        validatePassengerCount(request.getPassengerCount());

        if (request.getTerminalId() == null || request.getTerminalId().trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.UNAUTHORIZED_ACCESS, "终端ID不能为空");
        }
    }

    private void validateOrderId(String orderId) throws TicketSystemException {
        if (orderId == null || orderId.trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.ORDER_NOT_FOUND, "订单ID不能为空");
        }
    }

    // ==================== 日志记录方法 ====================

    private void logServiceCall(String methodName, String params) {
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) {
            System.out.println("SERVICE CALL: " + methodName + "(" + params + ")");
        }
    }

    private void logServiceSuccess(String methodName, long duration) {
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) {
            System.out.println("SERVICE SUCCESS: " + methodName + " completed in " + duration + "ms");
        }

        // 记录慢操作
        if (duration > CoreConfig.Monitoring.SLOW_OPERATION_THRESHOLD) {
            System.out.println("SLOW OPERATION WARNING: " + methodName + " took " + duration + "ms");
        }
    }

    private void logServiceWarning(String methodName, String message) {
        System.out.println("SERVICE WARNING: " + methodName + " - " + message);
    }

    private void logServiceError(String methodName, Exception e) {
        System.err.println("SERVICE ERROR: " + methodName + " - " + e.getMessage());
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) {
            e.printStackTrace();
        }
    }
}