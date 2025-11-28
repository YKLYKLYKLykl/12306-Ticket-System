package com.bupt.ticket.core.manager;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.core.config.CoreConfig;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.utils.TimeUtils;
import com.bupt.ticket.common.models.Order;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.time.LocalDateTime;

/**
 * 票务系统核心管理器
 * 负责余票管理、锁票机制、并发控制等核心业务逻辑
 * 实现 T1-T5 状态转换和 1分钟锁票超时机制
 */
public class TicketManager {

    // ==================== 单例模式 ====================
    // volatile 关键字确保多线程环境下的可见性和有序性
    private static volatile TicketManager instance;

    public static TicketManager getInstance() {
        // 第一次检查：避免不必要的同步（性能优化）
        if (instance == null) {
            // 同步块：确保只有一个线程可以进入创建实例
            synchronized (TicketManager.class) {
                // 第二次检查：防止多个线程同时通过第一次检查后重复创建实例
                if (instance == null) {
                    instance = new TicketManager();
                }
            }
        }
        return instance;
    }

    // ==================== 核心数据结构 ====================

    // 车次余票数据：车次ID -> 车次信息
    private final ConcurrentHashMap<String, Train> trainInventory = new ConcurrentHashMap<>();

    // 锁票记录：订单ID -> 锁票信息
    private final ConcurrentHashMap<String, TicketLock> ticketLocks = new ConcurrentHashMap<>();

    // 订单管理：订单ID -> 订单信息
    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();

    // 购票请求队列：用于处理并发购票请求
    private final BlockingQueue<PurchaseRequest> purchaseQueue =
            new LinkedBlockingQueue<>(CoreConfig.Concurrency.ORDER_QUEUE_CAPACITY);

    // 超时订单检查器
    private final ScheduledExecutorService timeoutChecker =
            Executors.newScheduledThreadPool(1);

    // 性能监控
    private final AtomicInteger totalTicketsSold = new AtomicInteger(0);
    private final AtomicInteger totalLockTimeouts = new AtomicInteger(0);
    private final AtomicInteger currentActiveLocks = new AtomicInteger(0);

    // 运行状态
    private volatile boolean isRunning = false;

    // ==================== 构造函数和初始化 ====================

    private TicketManager() {
        // 私有构造函数，防止外部实例化
    }

    /**
     * 启动票务管理器
     */
    public void start() {
        if (isRunning) {
            System.out.println("票务管理器已经在运行中");
            return;
        }

        isRunning = true;

        // 启动购票请求处理线程
        startPurchaseProcessor();

        // 启动锁票超时检查任务
        startTimeoutChecker();

        System.out.println("票务管理器启动成功");
        System.out.println("初始配置: " + getManagerStatus());
    }

    /**
     * 停止票务管理器
     */
    public void stop() {
        isRunning = false;

        // 关闭超时检查器
        timeoutChecker.shutdown();
        try {
            if (!timeoutChecker.awaitTermination(5, TimeUnit.SECONDS)) {
                timeoutChecker.shutdownNow();
            }
        } catch (InterruptedException e) {
            timeoutChecker.shutdownNow();
            Thread.currentThread().interrupt();
        }

        System.out.println("票务管理器已停止");
        System.out.println("最终统计: " + getManagerStatus());
    }

    // ==================== 车次管理 ====================

    /**
     * 添加或更新车次信息
     * @param train 车次信息
     */
    public synchronized void addOrUpdateTrain(Train train) {
        if (train == null || train.getTrainId() == null) {
            throw new IllegalArgumentException("车次信息不能为空");
        }

        // 验证车次数据完整性
        validateTrainData(train);

        trainInventory.put(train.getTrainId(), train);
        System.out.println("更新车次信息: " + train.getTrainId());
    }

    /**
     * 获取车次余票信息
     * @param trainId 车次ID
     * @return 车次信息，如果不存在返回null
     */
    public Train getTrainInventory(String trainId) {
        return trainInventory.get(trainId);
    }

    /**
     * 获取所有车次列表
     * @return 车次列表
     */
    public List<Train> getAllTrains() {
        return new ArrayList<>(trainInventory.values());
    }

    /**
     * 检查特定席位是否有足够余票
     * @param trainId 车次ID
     * @param seatType 席位类型
     * @param count 需要的票数
     * @return 是否足够
     */
    public boolean hasAvailableSeats(String trainId, String seatType, int count) {
        Train train = trainInventory.get(trainId);
        if (train == null) {
            return false;
        }

        Integer available = train.getSeatInventory().get(seatType);
        return available != null && available >= count;
    }

    // ==================== 购票核心逻辑 ====================

    /**
     * 提交购票请求到处理队列（T1转换）
     * @param request 购票请求
     * @return 是否成功提交
     */
    public boolean submitPurchaseRequest(PurchaseRequest request) {
        if (!isRunning) {
            System.out.println("❌ 票务管理器未运行，无法处理购票请求");
            return false;
        }

        // 验证购票请求参数
        if (!request.isValid()) {
            System.out.println("❌ 无效的购票请求: " + request.getValidationError());
            return false;
        }

        try {
            // 将请求放入处理队列
            boolean offered = purchaseQueue.offer(request, 2, TimeUnit.SECONDS);
            if (offered) {
                System.out.println("购票请求已提交到队列: " + request.getTrainId() + " " + request.getSeatType());
                return true;
            } else {
                System.out.println("❌ 购票请求队列已满，请稍后重试");
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.out.println("❌ 提交购票请求时被中断");
            return false;
        }
    }

    /**
     * 处理锁票请求（T2转换）
     * @param request 购票请求
     * @return 锁票结果
     */
    public LockResult processLockRequest(PurchaseRequest request) {
        if (!isRunning) {
            return LockResult.failure("票务系统未就绪", ErrorCode.SYSTEM_ERROR.name());
        }

        String trainId = request.getTrainId();
        String seatType = request.getSeatType();
        int passengerCount = request.getPassengerCount();

        // 对特定车次加锁，避免不同请求对同一车次的并发修改
        synchronized (getTrainLock(trainId)) {
            try {
                // 1. 检查车次是否存在
                Train train = trainInventory.get(trainId);
                if (train == null) {
                    return LockResult.failure("车次不存在: " + trainId, ErrorCode.INVALID_TRAIN_ID.name());
                }

                // 2. 检查席位类型是否存在
                Map<String, Integer> inventory = train.getSeatInventory();
                if (!inventory.containsKey(seatType)) {
                    return LockResult.failure("席位类型不存在: " + seatType, ErrorCode.INVALID_SEAT_TYPE.name());
                }

                // 3. 检查余票是否充足
                int availableSeats = inventory.get(seatType);
                if (availableSeats < passengerCount) {
                    return LockResult.failure("余票不足，当前余票: " + availableSeats,
                            ErrorCode.TICKET_NOT_AVAILABLE.name());
                }

                // 4. 执行锁票操作
                return executeLockTicket(train, seatType, passengerCount, request);

            } catch (Exception e) {
                System.err.println("❌ 锁票处理异常: " + e.getMessage());
                return LockResult.failure("锁票处理失败: " + e.getMessage(), ErrorCode.SYSTEM_ERROR.name());
            }
        }
    }

    /**
     * 执行具体的锁票操作
     */
    /**
     * 执行具体的锁票操作
     */
    private LockResult executeLockTicket(Train train, String seatType, int passengerCount, PurchaseRequest request) {
        String trainId = train.getTrainId();
        Map<String, Integer> inventory = train.getSeatInventory();

        // 1. 扣减余票
        int newInventory = inventory.get(seatType) - passengerCount;
        inventory.put(seatType, newInventory);

        // 2. 生成订单ID
        String orderId = generateOrderId();

        // 3. 创建订单并设置正确状态
        Order order = new Order(orderId, request.getTerminalId(), request);
        order.setStatus(OrderStatus.PENDING_PAYMENT);  // 🆕 明确设置状态
        order.setLockTimeout(TimeUtils.getFutureTime(AppConfig.Business.LOCK_TIMEOUT_SECONDS));

        // 4. TicketManager存储订单（只存储一次！）
        orders.put(orderId, order);
        System.out.println("✅ TicketManager存储订单: " + orderId + " 状态: " + order.getStatus());

        // 5. 事件通知 - 订单创建
        notifyOrderCreated(order);

        // 6. 创建锁票记录
        TicketLock ticketLock = new TicketLock(orderId, trainId, seatType, passengerCount, order.getLockTimeout());
        ticketLocks.put(orderId, ticketLock);

        // 🚨 删除重复的 orders.put(orderId, order) 调用！

        // 7. 更新统计信息
        currentActiveLocks.incrementAndGet();

        System.out.println("锁票成功: " + orderId +
                " 车次:" + trainId +
                " 席位:" + seatType +
                " 人数:" + passengerCount +
                " 状态:" + order.getStatus() +  // 🆕 添加状态显示
                " 超时时间:" + order.getLockTimeout());

        return LockResult.success(orderId, "锁票成功", AppConfig.Business.LOCK_TIMEOUT_SECONDS);
    }

    // ==================== 订单状态管理 ====================

    /**
     * 确认支付（T3转换）
     * @param orderId 订单ID
     * @return 支付结果
     */
    /**
     * 确认支付（T3转换）
     * @param orderId 订单ID
     * @return 支付结果
     */
    public synchronized boolean confirmPayment(String orderId) {
        System.out.println("💰 支付确认开始 - 订单ID: " + orderId);
        System.out.println("🔍 TicketManager当前订单数量: " + orders.size());
        System.out.println("🔍 TicketManager订单列表: " + orders.keySet());

        Order order = orders.get(orderId);
        if (order == null) {
            System.out.println("❌ 支付确认失败，订单不存在: " + orderId);
            System.out.println("🔍 可能原因: 1.订单未正确创建 2.订单ID不匹配 3.存储问题");
            return false;
        }

        // 记录旧状态用于事件通知
        OrderStatus oldStatus = order.getStatus();

        // 修复：简化状态检查逻辑
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            System.out.println("❌ 支付确认失败，订单状态不正确: " + orderId + " 状态:" + order.getStatus());
            return false;
        }

        // 检查是否已超时
        if (order.isLockExpired()) {
            System.out.println("❌ 支付确认失败，订单已超时: " + orderId);
            // 自动执行超时释放
            releaseExpiredLock(orderId);
            return false;
        }

        // 更新订单状态
        order.setStatus(OrderStatus.PAID);
        order.setPayTime(LocalDateTime.now());

        // 🚨 删除重复的状态更新代码！

        // 🆕 新增：事件通知 - 状态更新
        notifyOrderStatusUpdated(orderId, oldStatus, OrderStatus.PAID);

        // 🗑清理锁票记录（票已售出，不再需要锁）
        ticketLocks.remove(orderId);

        // 更新统计
        totalTicketsSold.addAndGet(getPassengerCountFromOrder(order));
        currentActiveLocks.decrementAndGet();

        System.out.println("支付确认成功: " + orderId);
        return true;
    }

    /**
     * 取消订单（T4转换）
     * @param orderId 订单ID
     * @return 取消结果
     */
    public synchronized boolean cancelOrder(String orderId) {
        Order order = orders.get(orderId);
        if (order == null) {
            System.out.println("❌ 取消订单失败，订单不存在: " + orderId);
            return false;
        }

        // 验证订单状态（使用Order类的方法）
        if (!order.canBeCancelled()) {
            System.out.println("❌ 取消订单失败，订单状态不正确: " + orderId + " 状态:" + order.getStatus());
            return false;
        }

        // 执行取消操作
        return executeOrderCancellation(orderId, order, "用户主动取消");
    }

    /**
     * 释放超时锁票（T5转换）
     * @param orderId 订单ID
     * @return 释放结果
     */
    public synchronized boolean releaseExpiredLock(String orderId) {
        Order order = orders.get(orderId);
        if (order == null) {
            return false;
        }

        // 只有待支付状态的订单才能超时释放
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            return false;
        }

        // 检查是否真的超时
        if (!order.isLockExpired()) {
            return false;
        }

        // 执行超时释放
        boolean success = executeOrderCancellation(orderId, order, "锁票超时自动释放");
        if (success) {
            totalLockTimeouts.incrementAndGet();
        }
        return success;
    }

    /**
     * 执行订单取消和票务释放
     */
    private boolean executeOrderCancellation(String orderId, Order order, String reason) {
        // 1. 更新订单状态（根据原因设置不同的取消状态）
        OrderStatus oldStatus = order.getStatus();
        OrderStatus newStatus = "锁票超时自动释放".equals(reason) ? OrderStatus.TIMEOUT : OrderStatus.CANCELLED;

        // 1. 更新订单状态
        order.setStatus(newStatus);

        // 🆕 新增：事件通知 - 状态更新
        notifyOrderStatusUpdated(orderId, oldStatus, newStatus);

        // 2. 释放锁定的票务
        TicketLock ticketLock = ticketLocks.get(orderId);
        if (ticketLock != null) {
            releaseLockedTickets(ticketLock);
            ticketLocks.remove(orderId);
        }

        // 3. 更新统计
        currentActiveLocks.decrementAndGet();

        System.out.println("🗑️ 订单取消: " + orderId + " 原因: " + reason);
        return true;
    }

    /**
     * 释放锁定的票务（将票数加回余票）
     */
    private void releaseLockedTickets(TicketLock ticketLock) {
        String trainId = ticketLock.getTrainId();
        String seatType = ticketLock.getSeatType();
        int count = ticketLock.getLockedCount();

        Train train = trainInventory.get(trainId);
        if (train != null) {
            Map<String, Integer> inventory = train.getSeatInventory();
            Integer current = inventory.get(seatType);
            if (current != null) {
                inventory.put(seatType, current + count);
                System.out.println("释放锁定票务: " + trainId + " " + seatType + " +" + count);
            }
        }
    }

    // ==================== 查询方法 ====================

    /**
     * 查询订单状态
     * @param orderId 订单ID
     * @return 订单信息
     */
    public Order queryOrderStatus(String orderId) {
        // 🆕 明确说明：只查询TicketManager自己的存储
        Order order = orders.get(orderId);
        if (order == null) {
            System.out.println("🔍 TicketManager查询: 订单不存在 - " + orderId);
        } else {
            System.out.println("🔍 TicketManager查询: 订单状态 - " + orderId + " = " + order.getStatus());
        }
        return order;
    }

    /**
     * 获取当前活跃锁票数量
     */
    public int getCurrentActiveLocks() {
        return currentActiveLocks.get();
    }

    /**
     * 获取管理器状态信息
     */
    public String getManagerStatus() {
        return String.format(
                "车次数量:%d, 活跃订单:%d, 总售票:%d, 总超时:%d, 队列大小:%d",
                trainInventory.size(),
                currentActiveLocks.get(),
                totalTicketsSold.get(),
                totalLockTimeouts.get(),
                purchaseQueue.size()
        );
    }

    // ==================== 内部方法 ====================

    /**
     * 启动购票请求处理线程
     */
    private void startPurchaseProcessor() {
        Thread processorThread = new Thread(() -> {
            System.out.println("启动购票请求处理器");

            while (isRunning || !purchaseQueue.isEmpty()) {
                try {
                    // 从队列中获取购票请求（阻塞式）
                    PurchaseRequest request = purchaseQueue.poll(1, TimeUnit.SECONDS);
                    if (request != null) {
                        processSinglePurchase(request);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    System.err.println("❌ 购票请求处理异常: " + e.getMessage());
                    e.printStackTrace();
                }
            }

            System.out.println("购票请求处理器已停止");
        });

        processorThread.setDaemon(true);
        processorThread.setName("Purchase-Processor");
        processorThread.start();
    }

    /**
     * 处理单个购票请求
     */
    private void processSinglePurchase(PurchaseRequest request) {
        try {
            System.out.println("处理购票请求: " + request.getTrainId() + " " + request.getSeatType());

            // 执行锁票
            LockResult result = processLockRequest(request);

            // 这里应该通过Socket返回结果给客户端
            // 在实际系统中，这里会调用回调或发送消息

            if (result.isSuccess()) {
                System.out.println("✅ 购票请求处理成功: " + result.getOrderId());
            } else {
                System.out.println("❌ 购票请求处理失败: " + result.getMessage());
            }

        } catch (Exception e) {
            System.err.println("❌ 处理购票请求时发生异常: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * 启动锁票超时检查任务
     */
    private void startTimeoutChecker() {
        timeoutChecker.scheduleAtFixedRate(() -> {
            if (!isRunning) return;

            try {
                checkAndReleaseExpiredLocks();
            } catch (Exception e) {
                System.err.println("❌ 超时检查任务异常: " + e.getMessage());
            }
        }, 10, CoreConfig.Concurrency.TICKET_LOCK_CLEANUP_INTERVAL, TimeUnit.SECONDS);

        System.out.println("锁票超时检查器已启动，检查间隔: " +
                CoreConfig.Concurrency.TICKET_LOCK_CLEANUP_INTERVAL + "秒");
    }

    /**
     * 检查并释放超时锁票
     */
    private void checkAndReleaseExpiredLocks() {
        int expiredCount = 0;

        // 修复：避免在遍历时修改集合的潜在问题
        // 创建副本进行遍历
        List<String> orderIds = new ArrayList<>(ticketLocks.keySet());

        for (String orderId : orderIds) {
            if (releaseExpiredLock(orderId)) {
                expiredCount++;
            }
        }

        if (expiredCount > 0) {
            System.out.println("超时检查: 释放了 " + expiredCount + " 个超时订单");
        }
    }

    /**
     * 生成唯一订单ID
     */
    private String generateOrderId() {
        return "ORDER_" + System.currentTimeMillis() + "_" +
                ThreadLocalRandom.current().nextInt(1000, 9999);
    }

    /**
     * 获取车次锁对象（用于同步）
     */
    private Object getTrainLock(String trainId) {
        // 使用intern确保相同车次ID返回同一个锁对象
        return trainId.intern();
    }

    /**
     * 从订单获取乘客数量
     */
    private int getPassengerCountFromOrder(Order order) {
        return order.getRequest() != null ?
                order.getRequest().getPassengerCount() : 1;
    }

    /**
     * 验证车次数据完整性
     */
    private void validateTrainData(Train train) {
        if (train.getSeatInventory() == null || train.getSeatInventory().isEmpty()) {
            throw new IllegalArgumentException("车次席位库存不能为空");
        }

        // 验证每个席位的票数在 0-200 范围内
        for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
            int ticketCount = entry.getValue();
            if (ticketCount < 0 || ticketCount > AppConfig.Business.MAX_TICKETS_PER_TRAIN) {
                throw new IllegalArgumentException(
                        "席位 " + entry.getKey() + " 的票数超出范围: " + ticketCount);
            }
        }
    }

    // ==================== 内部类 ====================

    /**
     * 锁票信息内部类
     */
    private static class TicketLock {
        private final String orderId;
        private final String trainId;
        private final String seatType;
        private final int lockedCount;
        private final LocalDateTime expireTime;

        public TicketLock(String orderId, String trainId, String seatType,
                          int lockedCount, LocalDateTime expireTime) {
            this.orderId = orderId;
            this.trainId = trainId;
            this.seatType = seatType;
            this.lockedCount = lockedCount;
            this.expireTime = expireTime;
        }

        // Getter方法
        public String getOrderId() { return orderId; }
        public String getTrainId() { return trainId; }
        public String getSeatType() { return seatType; }
        public int getLockedCount() { return lockedCount; }
        public LocalDateTime getExpireTime() { return expireTime; }

        public boolean isExpired() {
            return LocalDateTime.now().isAfter(expireTime);
        }
    }

    // ==================== 事件通知 ====================

    /**
     * 事件驱动同步：通知订单创建
     */
    private void notifyOrderCreated(Order order) {
        try {
            // 获取OrderManager实例（单例模式）
            OrderManager orderManager = OrderManager.getInstance();

            // 调用OrderManager的订单创建处理方法
            boolean success = orderManager.onOrderCreated(order);

            if (success) {
                System.out.println("🔄 TicketManager → OrderManager: 订单创建同步成功 - " + order.getOrderId());
            } else {
                System.err.println("❌ TicketManager → OrderManager: 订单创建同步失败 - " + order.getOrderId());
            }
        } catch (Exception e) {
            System.err.println("❌ 订单创建事件通知异常: " + e.getMessage());
        }
    }

    /**
     * 事件驱动同步：通知订单状态更新
     */
    private void notifyOrderStatusUpdated(String orderId, OrderStatus oldStatus, OrderStatus newStatus) {
        try {
            OrderManager orderManager = OrderManager.getInstance();
            boolean success = orderManager.onOrderStatusUpdated(orderId, oldStatus, newStatus);

            if (success) {
                System.out.println("🔄 TicketManager → OrderManager: 状态更新同步 - " +
                        orderId + " [" + oldStatus + " → " + newStatus + "]");
            }
        } catch (Exception e) {
            System.err.println("❌ 订单状态更新事件通知异常: " + e.getMessage());
        }
    }
}