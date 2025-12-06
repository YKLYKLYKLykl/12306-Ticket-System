package com.bupt.ticket.core.service;

import com.bupt.ticket.common.models.RefundResult;
import com.bupt.ticket.core.manager.OrderManager;
import com.bupt.ticket.common.models.Order;
import com.bupt.ticket.common.models.PurchaseRequest;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.exception.TicketSystemException;
import com.bupt.ticket.core.config.CoreConfig;

import java.util.List;
import java.util.Map;

/**
 * 订单服务实现类
 * 处理订单服务级别的逻辑：参数验证、异常处理、日志记录
 */
public class OrderServiceImpl implements OrderService {

    private final OrderManager orderManager;

    public OrderServiceImpl() {
        this.orderManager = OrderManager.getInstance();
    }

    // 注入Manager的构造函数，用于测试或特殊场景
    public OrderServiceImpl(OrderManager orderManager) {
        this.orderManager = orderManager;
    }

    // ==================== 订单创建和状态转换 ====================

    @Override
    public Order createOrder(String terminalId, PurchaseRequest request) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateTerminalId(terminalId);
            validatePurchaseRequest(request);

            // 记录请求日志
            logServiceCall("createOrder", "terminalId=" + terminalId + ", trainId=" + request.getTrainId());

            // 调用Manager创建订单
            Order order = orderManager.createOrder(terminalId, request);

            if (order != null) {
                logServiceSuccess("createOrder", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("createOrder", "创建订单失败");
                throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "创建订单失败");
            }

            return order;

        } catch (TicketSystemException e) {
            logServiceError("createOrder", e);
            throw e;
        } catch (Exception e) {
            logServiceError("createOrder", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "创建订单失败: " + e.getMessage());
        }
    }

    @Override
    public boolean lockSuccess(String orderId) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateOrderId(orderId);

            // 记录请求日志
            logServiceCall("lockSuccess", "orderId=" + orderId);

            // 调用Manager更新状态
            boolean result = orderManager.lockSuccess(orderId);

            if (result) {
                logServiceSuccess("lockSuccess", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("lockSuccess", "锁票成功状态更新失败");
            }

            return result;

        } catch (Exception e) {
            logServiceError("lockSuccess", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "更新锁票状态失败");
        }
    }

    @Override
    public boolean confirmPayment(String orderId, String paymentId) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateOrderId(orderId);
            validatePaymentId(paymentId);

            // 记录请求日志
            logServiceCall("confirmPayment", "orderId=" + orderId + ", paymentId=" + paymentId);

            // 调用Manager确认支付
            boolean result = orderManager.confirmPayment(orderId, paymentId);

            if (result) {
                logServiceSuccess("confirmPayment", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("confirmPayment", "支付确认失败");
            }

            return result;

        } catch (Exception e) {
            logServiceError("confirmPayment", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "确认支付失败");
        }
    }

    @Override
    public boolean cancelOrder(String orderId, String reason) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateOrderId(orderId);
            if (reason == null || reason.trim().isEmpty()) {
                reason = "用户取消";
            }

            // 记录请求日志
            logServiceCall("cancelOrder", "orderId=" + orderId + ", reason=" + reason);

            // 调用Manager取消订单
            boolean result = orderManager.cancelOrder(orderId, reason);

            if (result) {
                logServiceSuccess("cancelOrder", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("cancelOrder", "取消订单失败");
            }

            return result;

        } catch (Exception e) {
            logServiceError("cancelOrder", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "取消订单失败");
        }
    }

    @Override
    public boolean timeoutOrder(String orderId) throws TicketSystemException {
        long startTime = System.currentTimeMillis();

        try {
            // 参数验证
            validateOrderId(orderId);

            // 记录请求日志
            logServiceCall("timeoutOrder", "orderId=" + orderId);

            // 调用Manager处理超时
            boolean result = orderManager.timeoutOrder(orderId);

            if (result) {
                logServiceSuccess("timeoutOrder", System.currentTimeMillis() - startTime);
            } else {
                logServiceWarning("timeoutOrder", "订单超时处理失败");
            }

            return result;

        } catch (Exception e) {
            logServiceError("timeoutOrder", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "处理订单超时失败");
        }
    }

    // ==================== 订单查询 ====================

    @Override
    public Order getOrderById(String orderId) {
        try {
            // 参数验证
            if (orderId == null || orderId.trim().isEmpty()) {
                throw new TicketSystemException(ErrorCode.ORDER_NOT_FOUND, "订单ID不能为空");
            }

            return orderManager.getOrderById(orderId);

        } catch (Exception e) {
            logServiceError("getOrderById", e);
            return null;
        }
    }

    @Override
    public List<Order> getOrdersByTerminal(String terminalId) {
        try {
            // 参数验证
            validateTerminalId(terminalId);

            return orderManager.getOrdersByTerminal(terminalId);

        } catch (Exception e) {
            logServiceError("getOrdersByTerminal", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "查询终端订单失败");
        }
    }

    @Override
    public List<Order> getOrdersByTrain(String trainId) {
        try {
            // 参数验证
            if (trainId == null || trainId.trim().isEmpty()) {
                throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次ID不能为空");
            }

            return orderManager.getOrdersByTrain(trainId);

        } catch (Exception e) {
            logServiceError("getOrdersByTrain", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "查询车次订单失败");
        }
    }

    @Override
    public List<Order> getOrdersByStatus(OrderStatus status) {
        try {
            // 参数验证
            if (status == null) {
                throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "订单状态不能为空");
            }

            return orderManager.getOrdersByStatus(status);

        } catch (Exception e) {
            logServiceError("getOrdersByStatus", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "查询状态订单失败");
        }
    }

    @Override
    public List<Order> getExpiredOrders() {
        try {
            return orderManager.getExpiredOrders();
        } catch (Exception e) {
            logServiceError("getExpiredOrders", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "查询超时订单失败");
        }
    }

    // ==================== 统计和监控 ====================

    @Override
    public Map<String, Object> getOrderStatistics() {
        try {
            return orderManager.getOrderStatistics();
        } catch (Exception e) {
            logServiceError("getOrderStatistics", e);
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "获取订单统计失败");
        }
    }

    @Override
    public String getServiceStatus() {
        try {
            return "OrderService Status: " + orderManager.getManagerStatus();
        } catch (Exception e) {
            return "OrderService Status: ERROR - " + e.getMessage();
        }
    }

    // ==================== 参数验证方法 ====================

    private void validateTerminalId(String terminalId) throws TicketSystemException {
        if (terminalId == null || terminalId.trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.UNAUTHORIZED_ACCESS, "终端ID不能为空");
        }
    }

    private void validateOrderId(String orderId) throws TicketSystemException {
        if (orderId == null || orderId.trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.ORDER_NOT_FOUND, "订单ID不能为空");
        }
    }

    private void validatePaymentId(String paymentId) throws TicketSystemException {
        if (paymentId == null || paymentId.trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "支付ID不能为空");
        }
    }

    private void validatePurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        if (request == null) {
            throw new TicketSystemException(ErrorCode.INVALID_PASSENGER_COUNT, "购票请求不能为空");
        }

        if (request.getTrainId() == null || request.getTrainId().trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.INVALID_TRAIN_ID, "车次ID不能为空");
        }

        if (request.getSeatType() == null || request.getSeatType().trim().isEmpty()) {
            throw new TicketSystemException(ErrorCode.INVALID_SEAT_TYPE, "席位类型不能为空");
        }

        if (request.getPassengerCount() < 1 || request.getPassengerCount() > 5) {
            throw new TicketSystemException(ErrorCode.INVALID_PASSENGER_COUNT,
                    "购票人数必须在1-5人之间");
        }
    }

    @Override
    public List<Order> getRefundableOrders(String terminalId) {
        return orderManager.getRefundableOrders(terminalId);
    }

    @Override
    public RefundResult processRefund(String orderId) {
        return orderManager.processRefund(orderId);
    }

    // ==================== 日志记录方法 ====================

    private void logServiceCall(String methodName, String params) {
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) {
            System.out.println("ORDER SERVICE CALL: " + methodName + "(" + params + ")");
        }
    }

    private void logServiceSuccess(String methodName, long duration) {
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) {
            System.out.println("ORDER SERVICE SUCCESS: " + methodName + " completed in " + duration + "ms");
        }

        // 记录慢操作
        if (duration > CoreConfig.Monitoring.SLOW_OPERATION_THRESHOLD) {
            System.out.println("ORDER SERVICE SLOW OPERATION: " + methodName + " took " + duration + "ms");
        }
    }

    private void logServiceWarning(String methodName, String message) {
        System.out.println("ORDER SERVICE WARNING: " + methodName + " - " + message);
    }

    private void logServiceError(String methodName, Exception e) {
        System.err.println("ORDER SERVICE ERROR: " + methodName + " - " + e.getMessage());
        if (CoreConfig.Development.ENABLE_DEBUG_LOGGING) {
            e.printStackTrace();
        }
    }
}