package com.bupt.ticket.core.service;

import com.bupt.ticket.common.models.Order;
import com.bupt.ticket.common.models.PurchaseRequest;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.exception.TicketSystemException;

import java.util.List;
import java.util.Map;

/**
 * 订单服务接口
 * 对外提供统一的订单服务，处理订单相关的服务逻辑
 */
public interface OrderService {

    // ==================== 订单创建和状态转换 ====================

    /**
     * 创建新订单
     * @param terminalId 终端ID
     * @param request 购票请求
     * @return 创建的订单
     * @throws TicketSystemException 如果创建失败
     */
    Order createOrder(String terminalId, PurchaseRequest request) throws TicketSystemException;

    /**
     * 锁票成功，更新订单状态
     * @param orderId 订单ID
     * @return 是否成功转换
     * @throws TicketSystemException 如果状态转换失败
     */
    boolean lockSuccess(String orderId) throws TicketSystemException;

    /**
     * 确认支付成功
     * @param orderId 订单ID
     * @param paymentId 支付ID
     * @return 是否成功支付
     * @throws TicketSystemException 如果支付失败
     */
    boolean confirmPayment(String orderId, String paymentId) throws TicketSystemException;

    /**
     * 取消订单
     * @param orderId 订单ID
     * @param reason 取消原因
     * @return 是否成功取消
     * @throws TicketSystemException 如果取消失败
     */
    boolean cancelOrder(String orderId, String reason) throws TicketSystemException;

    /**
     * 订单超时处理
     * @param orderId 订单ID
     * @return 是否成功标记超时
     * @throws TicketSystemException 如果操作失败
     */
    boolean timeoutOrder(String orderId) throws TicketSystemException;

    // ==================== 订单查询 ====================

    /**
     * 根据订单ID查询订单
     * @param orderId 订单ID
     * @return 订单信息
     */
    Order getOrderById(String orderId);

    /**
     * 根据终端ID查询订单列表
     * @param terminalId 终端ID
     * @return 订单列表
     */
    List<Order> getOrdersByTerminal(String terminalId);

    /**
     * 根据车次ID查询订单列表
     * @param trainId 车次ID
     * @return 订单列表
     */
    List<Order> getOrdersByTrain(String trainId);

    /**
     * 根据状态查询订单列表
     * @param status 订单状态
     * @return 订单列表
     */
    List<Order> getOrdersByStatus(OrderStatus status);

    /**
     * 查询超时订单列表
     * @return 超时的订单列表
     */
    List<Order> getExpiredOrders();

    // ==================== 统计和监控 ====================

    /**
     * 获取订单统计信息
     * @return 统计信息映射
     */
    Map<String, Object> getOrderStatistics();

    /**
     * 获取服务状态信息
     * @return 状态信息字符串
     */
    String getServiceStatus();
}