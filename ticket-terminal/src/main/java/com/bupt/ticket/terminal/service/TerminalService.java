package com.bupt.ticket.terminal.service;

import com.bupt.ticket.common.models.*;
import java.util.List;

/**
 * 终端服务接口 - 完整版（包含退票功能）
 */
public interface TerminalService {

    // ==================== 终端管理 ====================
    boolean registerTerminal();
    boolean unregisterTerminal();
    boolean sendHeartbeat();

    // ==================== 数据查询 ====================
    List<Train> refreshTrainList();
    Train queryTrainDetail(String trainId);
    Order queryOrderStatus(String orderId);

    // ==================== 购票流程 ====================
    LockResult lockTickets(PurchaseRequest request);
    boolean confirmPurchase(String orderId);
    boolean cancelOrder(String orderId);

    // ==================== 退票功能 ====================
    /**
     * 申请退票
     * @param orderId 订单号
     * @param refundReason 退票原因
     * @return 退票结果
     */
    RefundResult applyRefund(String orderId, String refundReason);

    /**
     * 查询退票策略
     * @param orderId 订单号
     * @return 退票策略信息
     */
    RefundPolicy queryRefundPolicy(String orderId);

    /**
     * 查询可退票订单列表
     * @return 可退票订单列表
     */
    List<Order> getRefundableOrders();

    /**
     * 取消退票申请
     * @param refundId 退款单号
     * @return 是否取消成功
     */
    boolean cancelRefund(String refundId);

    // ==================== 系统状态 ====================
    TerminalStatus getTerminalStatus();
    boolean checkSystemHealth();

    // 在 TerminalServiceImpl.java 中添加按日期查询的方法
    List<Train> queryTrainsByDate(String travelDate);

    List<Order> getAllOrdersByTerminal(String terminalId) throws Exception;
}