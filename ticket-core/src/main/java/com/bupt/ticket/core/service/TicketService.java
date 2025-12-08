package com.bupt.ticket.core.service;

import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.exception.TicketSystemException;

import java.util.List;

/**
 * 票务服务接口
 * 对外提供统一的票务服务，处理服务级别的逻辑和异常
 */
public interface TicketService {

    // ==================== 车次管理 ====================

    /**
     * 添加或更新车次信息
     * @param train 车次信息
     * @throws TicketSystemException 如果车次信息无效或操作失败
     */
    void addOrUpdateTrain(Train train) throws TicketSystemException;

    /**
     * 获取车次余票信息
     * @param trainId 车次ID
     * @return 车次信息，如果不存在返回null
     */
    Train getTrainInventory(String trainId);

    /**
     * 获取所有车次列表
     * @return 车次列表
     */
    List<Train> getAllTrains();

    /**
     * 检查特定席位是否有足够余票
     * @param trainId 车次ID
     * @param seatType 席位类型
     * @param count 需要的票数
     * @return 是否足够
     * @throws TicketSystemException 如果参数无效
     */
    boolean hasAvailableSeats(String trainId, String seatType, int count) throws TicketSystemException;

    // ==================== 购票流程 ====================

    /**
     * 提交购票请求到处理队列
     * @param request 购票请求
     * @return 是否成功提交
     * @throws TicketSystemException 如果请求无效或系统繁忙
     */
    boolean submitPurchaseRequest(PurchaseRequest request) throws TicketSystemException;

    /**
     * 处理锁票请求
     * @param request 购票请求
     * @return 锁票结果
     * @throws TicketSystemException 如果锁票失败
     */
    LockResult processLockRequest(PurchaseRequest request) throws TicketSystemException;

    /**
     * 确认支付
     * @param orderId 订单ID
     * @return 支付结果
     * @throws TicketSystemException 如果支付失败
     */
    boolean confirmPayment(String orderId) throws TicketSystemException;

    /**
     * 取消订单
     * @param orderId 订单ID
     * @return 取消结果
     * @throws TicketSystemException 如果取消失败
     */
    boolean cancelOrder(String orderId) throws TicketSystemException;

    // ==================== 查询方法 ====================

    /**
     * 查询订单状态
     * @param orderId 订单ID
     * @return 订单信息
     */
    Order queryOrderStatus(String orderId);

    /**
     * 获取服务状态信息
     * @return 状态信息字符串
     */
    String getServiceStatus();

    List<com.bupt.ticket.core.socket.ClientHandler> getConnectedClients();
}