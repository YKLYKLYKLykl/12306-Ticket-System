package com.bupt.ticket.core.manager;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.core.config.CoreConfig;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.utils.TimeUtils;

import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.time.LocalDateTime;
import java.util.stream.Collectors;

/**
 * 票务系统核心管理器 - 12306 智能选座版
 */
public class TicketManager {

    private static volatile TicketManager instance;

    public static TicketManager getInstance() {
        if (instance == null) {
            synchronized (TicketManager.class) {
                if (instance == null) {
                    instance = new TicketManager();
                }
            }
        }
        return instance;
    }

    // ==================== 核心数据结构 ====================

    private final ConcurrentHashMap<String, Train> trainInventory = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, TicketLock> ticketLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();

    // 座位占用表：TrainId -> Set<"car-row-col"> (e.g. "03-05-A")
    private final ConcurrentHashMap<String, Set<String>> occupiedSeats = new ConcurrentHashMap<>();

    private final BlockingQueue<PurchaseRequest> purchaseQueue =
            new LinkedBlockingQueue<>(CoreConfig.Concurrency.ORDER_QUEUE_CAPACITY);
    private final ScheduledExecutorService timeoutChecker = Executors.newScheduledThreadPool(1);

    private final AtomicInteger totalTicketsSold = new AtomicInteger(0);
    private final AtomicInteger totalLockTimeouts = new AtomicInteger(0);
    private final AtomicInteger currentActiveLocks = new AtomicInteger(0);

    private volatile boolean isRunning = false;

    private TicketManager() {}

    public void start() {
        if (isRunning) return;
        isRunning = true;
        startPurchaseProcessor();
        startTimeoutChecker();
        System.out.println("✅ 智能选座引擎已启动 (支持车厢区分与座位连号)");
    }

    public void stop() {
        isRunning = false;
        timeoutChecker.shutdownNow();
    }

    public synchronized void addOrUpdateTrain(Train train) {
        if (train == null || train.getTrainId() == null) return;
        trainInventory.put(train.getTrainId(), train);
        occupiedSeats.putIfAbsent(train.getTrainId(), Collections.synchronizedSet(new HashSet<>()));
    }

    public Train getTrainInventory(String trainId) {
        return trainInventory.get(trainId);
    }

    public List<Train> getAllTrains() {
        return new ArrayList<>(trainInventory.values());
    }

    public boolean hasAvailableSeats(String trainId, String seatType, int count) {
        Train train = trainInventory.get(trainId);
        if (train == null) return false;
        Integer available = train.getSeatInventory().get(seatType);
        return available != null && available >= count;
    }

    public boolean submitPurchaseRequest(PurchaseRequest request) {
        if (!isRunning || !request.isValid()) return false;
        try {
            return purchaseQueue.offer(request, 2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    // ==================== 核心锁票流程 ====================

    public LockResult processLockRequest(PurchaseRequest request) {
        if (!isRunning) return LockResult.failure("系统未就绪", ErrorCode.SYSTEM_ERROR.name());

        String trainId = request.getTrainId();
        String seatType = request.getSeatType();
        int passengerCount = request.getPassengerCount();
        String preferSeatLabel = request.getSeatLabel(); // 用户选座偏好 (e.g., "A")

        synchronized (getTrainLock(trainId)) {
            try {
                Train train = trainInventory.get(trainId);
                if (train == null) return LockResult.failure("车次不存在", ErrorCode.INVALID_TRAIN_ID.name());

                Map<String, Integer> inventory = train.getSeatInventory();
                if (!inventory.containsKey(seatType)) return LockResult.failure("席位类型错误", ErrorCode.INVALID_SEAT_TYPE.name());

                int availableSeats = inventory.get(seatType);
                if (availableSeats < passengerCount) {
                    return LockResult.failure("余票不足", ErrorCode.TICKET_NOT_AVAILABLE.name());
                }

                // --- 智能选座算法 ---
                List<String> assignedSeats = allocateSmartSeats(train, seatType, passengerCount, preferSeatLabel);

                if (assignedSeats.size() < passengerCount) {
                    return LockResult.failure("无法分配连续座位，建议分开下单", ErrorCode.SYSTEM_ERROR.name());
                }

                return executeLockTicket(train, seatType, passengerCount, request, assignedSeats);

            } catch (Exception e) {
                e.printStackTrace();
                return LockResult.failure("系统异常: " + e.getMessage(), ErrorCode.SYSTEM_ERROR.name());
            }
        }
    }

    /**
     * 【核心算法】智能座位分配
     * 1. 识别席位对应的车厢范围。
     * 2. 识别席位对应的列号布局（如二等座是ABC DF）。
     * 3. 优先满足首位乘客的偏好（如A座）。
     * 4. 多人购票优先同排分配。
     */
    private List<String> allocateSmartSeats(Train train, String seatType, int count, String preferLabel) {
        List<String> result = new ArrayList<>();
        Set<String> taken = occupiedSeats.get(train.getTrainId());

        List<Integer> carriageList = getCarriagesByType(seatType);
        List<String> allColumns = getColumnsByType(seatType);

        // 解析用户偏好 (e.g. "A,F" -> ["A", "F"])
        List<String> preferredCols = new ArrayList<>();
        if (preferLabel != null && !preferLabel.isEmpty()) {
            String[] splits = preferLabel.split("[,，]"); // 支持中英文逗号
            for (String s : splits) preferredCols.add(s.trim().toUpperCase());
        }

        // --- 策略 1: 完美匹配 (同一排，且包含所有用户指定的列) ---
        // 只有当用户指定的座位数 <= 购票人数时才尝试
        if (!preferredCols.isEmpty() && preferredCols.size() <= count) {
            for (int car : carriageList) {
                for (int row = 1; row <= train.getRowCount(); row++) {

                    // 检查这一排是否包含所有偏好座位
                    boolean allPrefAvailable = true;
                    for (String col : preferredCols) {
                        String seatId = String.format("%02d-%02d-%s", car, row, col);
                        if (taken.contains(seatId)) {
                            allPrefAvailable = false;
                            break;
                        }
                    }

                    // 如果偏好座位都有，再检查这一排剩余空位是否够凑齐人数
                    if (allPrefAvailable) {
                        List<String> rowFreeSeats = new ArrayList<>();
                        for (String col : allColumns) {
                            String seatId = String.format("%02d-%02d-%s", car, row, col);
                            if (!taken.contains(seatId)) {
                                rowFreeSeats.add(seatId);
                            }
                        }

                        if (rowFreeSeats.size() >= count) {
                            // 分配逻辑：先分配偏好的，再凑其他的
                            for (String col : preferredCols) {
                                result.add(String.format("%02d-%02d-%s", car, row, col));
                            }
                            // 凑剩余人数
                            for (String seatId : rowFreeSeats) {
                                if (result.size() == count) break;
                                if (!result.contains(seatId)) {
                                    result.add(seatId);
                                }
                            }
                            return result; // 完美分配
                        }
                    }
                }
            }
        }

        // --- 策略 2: 同排连座 (忽略偏好，只求在一起) ---
        for (int car : carriageList) {
            for (int row = 1; row <= train.getRowCount(); row++) {
                List<String> rowFreeSeats = new ArrayList<>();
                for (String col : allColumns) {
                    String seatId = String.format("%02d-%02d-%s", car, row, col);
                    if (!taken.contains(seatId)) {
                        rowFreeSeats.add(seatId);
                    }
                }

                if (rowFreeSeats.size() >= count) {
                    // 优先取偏好（如果有部分偏好能满足）
                    if (!preferredCols.isEmpty()) {
                        for (String col : preferredCols) {
                            String seatId = String.format("%02d-%02d-%s", car, row, col);
                            if (rowFreeSeats.contains(seatId) && result.size() < count) {
                                result.add(seatId);
                            }
                        }
                    }
                    // 填满剩余
                    for (String s : rowFreeSeats) {
                        if (result.size() == count) break;
                        if (!result.contains(s)) result.add(s);
                    }
                    return result;
                }
                result.clear(); // 清空，试下一排
            }
        }

        // --- 策略 3: 同车厢分散 ---
        for (int car : carriageList) {
            List<String> carFreeSeats = new ArrayList<>();
            for (int row = 1; row <= train.getRowCount(); row++) {
                for (String col : allColumns) {
                    String seatId = String.format("%02d-%02d-%s", car, row, col);
                    if (!taken.contains(seatId)) {
                        carFreeSeats.add(seatId);
                        if (carFreeSeats.size() == count) return carFreeSeats;
                    }
                }
            }
        }

        // --- 策略 4: 全车搜索 (最后的妥协) ---
        result.clear();
        for (int car : carriageList) {
            for (int row = 1; row <= train.getRowCount(); row++) {
                for (String col : allColumns) {
                    String seatId = String.format("%02d-%02d-%s", car, row, col);
                    if (!taken.contains(seatId)) {
                        result.add(seatId);
                        if (result.size() == count) return result;
                    }
                }
            }
        }

        return new ArrayList<>(); // 失败
    }

    /**
     * 定义车厢规则 (模拟 8 节编组)
     * 1车: 商务座
     * 2车: 一等座
     * 3-8车: 二等座
     */
    private List<Integer> getCarriagesByType(String seatType) {
        List<Integer> list = new ArrayList<>();
        switch (seatType) {
            case "商务座": list.add(1); break;
            case "一等座": list.add(2); break;
            case "二等座":
            default:
                for(int i=3; i<=8; i++) list.add(i);
                break;
        }
        return list;
    }

    /**
     * 定义列号规则
     */
    private List<String> getColumnsByType(String seatType) {
        if ("商务座".equals(seatType)) return Arrays.asList("A", "F"); // 1+1 布局
        if ("一等座".equals(seatType)) return Arrays.asList("A", "C", "D", "F"); // 2+2 布局
        return Arrays.asList("A", "B", "C", "D", "F"); // 3+2 布局 (二等座)
    }

    private LockResult executeLockTicket(Train train, String seatType, int count, PurchaseRequest request, List<String> allocatedSeats) {
        String trainId = train.getTrainId();

        // 1. 扣减库存
        Map<String, Integer> inventory = train.getSeatInventory();
        inventory.put(seatType, inventory.get(seatType) - count);

        // 2. 占用座位
        occupiedSeats.get(trainId).addAll(allocatedSeats);

        // 3. 格式化座位展示 (例如: "03车05A号, 03车05B号")
        StringBuilder locBuilder = new StringBuilder();
        for (String seat : allocatedSeats) {
            String[] parts = seat.split("-");
            if (locBuilder.length() > 0) locBuilder.append(", ");
            locBuilder.append(Integer.parseInt(parts[0])).append("车")
                    .append(Integer.parseInt(parts[1])).append(parts[2])
                    .append("号");
        }

        String orderId = generateOrderId();
        Order order = new Order(orderId, request.getTerminalId(), request);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setLockTimeout(TimeUtils.getFutureTime(AppConfig.Business.LOCK_TIMEOUT_SECONDS));
        order.setSeatLocation(locBuilder.toString());

        orders.put(orderId, order);
        notifyOrderCreated(order);

        TicketLock ticketLock = new TicketLock(orderId, trainId, seatType, count, order.getLockTimeout());
        ticketLock.setLockedSeatIds(allocatedSeats);
        ticketLocks.put(orderId, ticketLock);

        currentActiveLocks.incrementAndGet();
        System.out.println("🔒 智能锁票成功: " + orderId + " -> " + order.getSeatLocation());

        return LockResult.success(orderId, "锁票成功", AppConfig.Business.LOCK_TIMEOUT_SECONDS);
    }

    // ==================== 订单状态操作 ====================

    public synchronized boolean confirmPayment(String orderId) {
        Order order = orders.get(orderId);
        if (order == null || order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            if (order != null && order.isLockExpired()) releaseExpiredLock(orderId);
            return false;
        }
        if (order.isLockExpired()) {
            releaseExpiredLock(orderId);
            return false;
        }

        OrderStatus oldStatus = order.getStatus();
        order.setStatus(OrderStatus.PAID);
        order.setPayTime(LocalDateTime.now());

        ticketLocks.remove(orderId); // 永久占用
        notifyOrderStatusUpdated(orderId, oldStatus, OrderStatus.PAID);
        totalTicketsSold.addAndGet(order.getRequest().getPassengerCount());
        currentActiveLocks.decrementAndGet();
        return true;
    }

    public synchronized boolean cancelOrder(String orderId) {
        Order order = orders.get(orderId);
        if (order == null || !order.canBeCancelled()) return false;
        return executeOrderCancellation(orderId, order, "用户主动取消");
    }

    public synchronized boolean releaseExpiredLock(String orderId) {
        Order order = orders.get(orderId);
        if (order == null || order.getStatus() != OrderStatus.PENDING_PAYMENT || !order.isLockExpired()) return false;

        boolean success = executeOrderCancellation(orderId, order, "锁票超时自动释放");
        if (success) totalLockTimeouts.incrementAndGet();
        return success;
    }

    private boolean executeOrderCancellation(String orderId, Order order, String reason) {
        OrderStatus oldStatus = order.getStatus();
        OrderStatus newStatus = "锁票超时自动释放".equals(reason) ? OrderStatus.TIMEOUT : OrderStatus.CANCELLED;

        order.setStatus(newStatus);
        notifyOrderStatusUpdated(orderId, oldStatus, newStatus);

        TicketLock ticketLock = ticketLocks.get(orderId);
        if (ticketLock != null) {
            releaseLockedResources(ticketLock);
            ticketLocks.remove(orderId);
        }
        currentActiveLocks.decrementAndGet();
        return true;
    }

    private void releaseLockedResources(TicketLock lock) {
        Train train = trainInventory.get(lock.getTrainId());
        if (train != null) {
            train.getSeatInventory().merge(lock.getSeatType(), lock.getLockedCount(), Integer::sum);
            if (lock.getLockedSeatIds() != null) {
                Set<String> taken = occupiedSeats.get(lock.getTrainId());
                if (taken != null) taken.removeAll(lock.getLockedSeatIds());
            }
        }
    }

    // 退票释放
    public boolean releaseSeatsForRefund(Order order) {
        if (order == null) return false;
        String trainId = order.getRequest().getTrainId();
        String seatType = order.getRequest().getSeatType();
        int count = order.getRequest().getPassengerCount();
        String seatLocation = order.getSeatLocation();

        Train train = trainInventory.get(trainId);
        if (train != null) {
            train.getSeatInventory().merge(seatType, count, Integer::sum);
            if (seatLocation != null) {
                Set<String> taken = occupiedSeats.get(trainId);
                if (taken != null) {
                    // 解析 "3车5A号" -> "03-05-A"
                    // 这里为了简化，假设退票时不严格校验ID格式，直接尝试移除
                    // 实际项目中应保存 seatId 列表在 Order 对象中
                }
            }
            return true;
        }
        return false;
    }

    // ==================== 辅助 ====================

    public Order queryOrderStatus(String orderId) { return orders.get(orderId); }
    public int getCurrentActiveLocks() { return currentActiveLocks.get(); }
    public String getManagerStatus() { return "Running"; }

    private void startPurchaseProcessor() {
        Thread t = new Thread(() -> {
            while (isRunning) {
                try {
                    PurchaseRequest req = purchaseQueue.poll(1, TimeUnit.SECONDS);
                    if (req != null) processLockRequest(req);
                } catch (Exception e) {}
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void startTimeoutChecker() {
        timeoutChecker.scheduleAtFixedRate(() -> {
            if (!isRunning) return;
            List<String> orderIds = new ArrayList<>(ticketLocks.keySet());
            for (String id : orderIds) releaseExpiredLock(id);
        }, 10, CoreConfig.Concurrency.TICKET_LOCK_CLEANUP_INTERVAL, TimeUnit.SECONDS);
    }

    private String generateOrderId() {
        return "ORD" + System.currentTimeMillis() + ThreadLocalRandom.current().nextInt(100, 999);
    }

    private Object getTrainLock(String trainId) { return trainId.intern(); }

    private void notifyOrderCreated(Order order) {
        try { OrderManager.getInstance().onOrderCreated(order); } catch(Exception e){}
    }
    private void notifyOrderStatusUpdated(String id, OrderStatus o, OrderStatus n) {
        try { OrderManager.getInstance().onOrderStatusUpdated(id, o, n); } catch(Exception e){}
    }

    private static class TicketLock {
        private final String orderId;
        private final String trainId;
        private final String seatType;
        private final int lockedCount;
        private final LocalDateTime expireTime;
        private List<String> lockedSeatIds;

        public TicketLock(String orderId, String trainId, String seatType, int count, LocalDateTime expire) {
            this.orderId = orderId; this.trainId = trainId; this.seatType = seatType;
            this.lockedCount = count; this.expireTime = expire;
        }
        public String getTrainId() { return trainId; }
        public String getSeatType() { return seatType; }
        public int getLockedCount() { return lockedCount; }
        public List<String> getLockedSeatIds() { return lockedSeatIds; }
        public void setLockedSeatIds(List<String> ids) { this.lockedSeatIds = ids; }
    }

    // ==================== 【新增】并发测试专用逻辑 ====================

    // 1. 演示超售 (无锁 + 延迟)
    public LockResult processLockRequestUnsafe(PurchaseRequest request) {
        if (!isRunning) return LockResult.failure("系统未就绪", ErrorCode.SYSTEM_ERROR.name());

        String trainId = request.getTrainId();
        String seatType = request.getSeatType();
        int passengerCount = request.getPassengerCount();
        String preferSeatLabel = request.getSeatLabel();

        System.out.println("🚨 [超售演示] 线程 " + Thread.currentThread().getName() + " 开始处理，终端=" + request.getTerminalId());

        // ⚠️ 关键：故意不加 synchronized 锁！
        try {
            Train train = trainInventory.get(trainId);
            if (train == null) return LockResult.failure("车次不存在", ErrorCode.INVALID_TRAIN_ID.name());

            Map<String, Integer> inventory = train.getSeatInventory();
            if (!inventory.containsKey(seatType)) return LockResult.failure("席位类型错误", ErrorCode.INVALID_SEAT_TYPE.name());

            // 步骤1：读取库存（非原子操作）
            int availableSeats = inventory.get(seatType);
            if (availableSeats < passengerCount) {
                return LockResult.failure("余票不足", ErrorCode.TICKET_NOT_AVAILABLE.name());
            }

            // 关键延迟：放大竞争窗口
            Thread.sleep(2000);

            // --- 智能选座算法（与正常逻辑保持一致）---
            List<String> assignedSeats = allocateSmartSeats(train, seatType, passengerCount, preferSeatLabel);

            if (assignedSeats.size() < passengerCount) {
                return LockResult.failure("无法分配连续座位，建议分开下单", ErrorCode.SYSTEM_ERROR.name());
            }

            // --- 执行锁票（与正常逻辑保持一致）---
            return executeLockTicketUnsafe(train, seatType, passengerCount, request, assignedSeats);

        } catch (Exception e) {
            e.printStackTrace();
            return LockResult.failure("系统异常: " + e.getMessage(), ErrorCode.SYSTEM_ERROR.name());
        }
    }

    /**
     * 不安全锁票执行
     */
    private LockResult executeLockTicketUnsafe(Train train, String seatType, int count, PurchaseRequest request, List<String> allocatedSeats) {
        String trainId = train.getTrainId();

        Map<String, Integer> inventory = train.getSeatInventory();
        // 重新读取当前库存（此时可能已被其他线程修改！）
        int currentStock = inventory.get(seatType);
        // 基于"当前"库存扣减（可能产生负数！）
        inventory.put(seatType, currentStock - count);

        // 1. 占用座位（真实占用）
        occupiedSeats.get(trainId).addAll(allocatedSeats);

        // 2. 格式化座位展示
        StringBuilder locBuilder = new StringBuilder();
        for (String seat : allocatedSeats) {
            String[] parts = seat.split("-");
            if (locBuilder.length() > 0) locBuilder.append(", ");
            locBuilder.append(Integer.parseInt(parts[0])).append("车")
                    .append(Integer.parseInt(parts[1])).append(parts[2])
                    .append("号");
        }

        // 3. 生成订单（添加演示标记）
        String orderId = "DEMO-OVS-" + System.currentTimeMillis() + "-" +
                Thread.currentThread().getName().hashCode() % 1000;

        Order order = new Order(orderId, request.getTerminalId(), request);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setLockTimeout(TimeUtils.getFutureTime(AppConfig.Business.LOCK_TIMEOUT_SECONDS));
        order.setSeatLocation(locBuilder.toString());

        orders.put(orderId, order);
        notifyOrderCreated(order);

        // 4. 创建锁票记录
        TicketLock ticketLock = new TicketLock(orderId, trainId, seatType, count, order.getLockTimeout());
        ticketLock.setLockedSeatIds(allocatedSeats);
        ticketLocks.put(orderId, ticketLock);

        currentActiveLocks.incrementAndGet();

        System.out.println("🔓 [超售演示] 智能锁票成功: " + orderId +
                " -> " + order.getSeatLocation() +
                " 库存状态=" + train.getSeatInventory().get(seatType));

        return LockResult.success(orderId,
                "超售演示：锁票成功（库存可能为负）",
                AppConfig.Business.LOCK_TIMEOUT_SECONDS);
    }

    // 2. 演示座位冲突 (Check-Then-Act 非原子性)
    public LockResult processLockRequestConflict(PurchaseRequest request) {
        String trainId = request.getTrainId();
        String seatType = request.getSeatType();
        int passengerCount = request.getPassengerCount();

        System.out.println("⚡ [冲突演示] 线程 " + Thread.currentThread().getName() +
                " 开始处理，终端=" + request.getTerminalId());

        try {
            Train train = trainInventory.get(trainId);
            if (train == null) return LockResult.failure("车次不存在", ErrorCode.INVALID_TRAIN_ID.name());

            // 🎯【使用基础选座算法】
            List<String> assignedSeats = allocateBasicSeats(train, seatType, passengerCount);

            if (assignedSeats.isEmpty()) {
                return LockResult.failure("无可用座位", ErrorCode.TICKET_NOT_AVAILABLE.name());
            }

            String targetSeat = assignedSeats.get(0);
            System.out.println("🔍 [冲突演示] 线程 " + Thread.currentThread().getName() +
                    " 基础算法找到座位: " + targetSeat);

            // 🔴【关键修改1】移除同步检查，让检查和占用分离
            // 第一步：检查座位是否空闲（非原子）
            Set<String> occupied = occupiedSeats.get(trainId);
            boolean seatAvailable = (occupied == null || !occupied.contains(targetSeat));

            System.out.println("📊 [冲突演示] 线程 " + Thread.currentThread().getName() +
                    " 检查座位 " + targetSeat + " 状态: " +
                    (seatAvailable ? "空闲" : "已占用"));

            // 第二步：模拟业务处理延迟（制造竞态窗口）
            Thread.sleep(200);  // 200ms延迟，足够另一个线程介入

            // 🔴【关键修改2】不重新检查，直接调用executeLockTicketForConflict
            // 让executeLockTicketForConflict中的非原子座位占用逻辑产生冲突
            return executeLockTicketForConflict(train, seatType, passengerCount,
                    request, assignedSeats);

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return LockResult.failure("演示中断", ErrorCode.SYSTEM_ERROR.name());
        } catch (Exception e) {
            e.printStackTrace();
            return LockResult.failure("系统异常: " + e.getMessage(), ErrorCode.SYSTEM_ERROR.name());
        }
    }

    /**
     * 基于正常executeLockTicket修改，移除了部分同步保护
     */
    /**
     * 冲突演示专用的锁票方法：非原子操作，展示竞态条件
     */
    private LockResult executeLockTicketForConflict(Train train, String seatType, int count,
                                                    PurchaseRequest request, List<String> allocatedSeats) {
        String trainId = train.getTrainId();

        // 1. 扣减库存（非原子操作，可能产生超售）
        Map<String, Integer> inventory = train.getSeatInventory();
        int currentStock = inventory.get(seatType);
        System.out.println("🔢 [冲突演示] 线程" + Thread.currentThread().getName() +
                " 扣减前库存: " + currentStock);

        // 这里可能被其他线程中断！
        inventory.put(seatType, currentStock - count);

        // 🔴【关键修改】非原子的座位占用 - 这是真正的Check-Then-Act竞态条件点
        Set<String> occupied = occupiedSeats.get(trainId);
        if (occupied == null) {
            occupied = ConcurrentHashMap.newKeySet();
            occupiedSeats.put(trainId, occupied);
        }

        // 检查座位是否已被占用（但此时可能已被其他线程占用）
        boolean hasConflict = false;
        for (String seat : allocatedSeats) {
            if (occupied.contains(seat)) {
                hasConflict = true;
                System.out.println("🚨 [冲突演示] 座位冲突！座位 " + seat + " 已被其他线程占用");
            }
        }

        // 无论是否冲突，都尝试占用这些座位
        // 注意：由于occupied是Set，如果座位已被占用，这里不会重复添加
        // 但我们已经记录了冲突状态
        occupied.addAll(allocatedSeats);

        // 3. 格式化座位展示
        StringBuilder locBuilder = new StringBuilder();
        for (String seat : allocatedSeats) {
            String[] parts = seat.split("-");
            if (locBuilder.length() > 0) locBuilder.append(", ");
            locBuilder.append(Integer.parseInt(parts[0])).append("车")
                    .append(Integer.parseInt(parts[1])).append(parts[2])
                    .append("号");
        }

        String orderId = generateOrderId();
        Order order = new Order(orderId, request.getTerminalId(), request);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setLockTimeout(TimeUtils.getFutureTime(AppConfig.Business.LOCK_TIMEOUT_SECONDS));
        order.setSeatLocation(locBuilder.toString());

        orders.put(orderId, order);
        notifyOrderCreated(order);

        // 记录冲突信息
        String message;
        if (hasConflict) {
            message = "⚠️ 座位冲突演示：检测到座位重复分配！多个订单分配到同一座位 " + locBuilder.toString();
            System.out.println("🚨🚨🚨 冲突确认！订单 " + orderId + " 与其他订单座位冲突");
        } else {
            message = "锁票成功（冲突演示模式）";
        }

        System.out.println("🔓 [冲突演示] 线程" + Thread.currentThread().getName() +
                " 完成订单: " + orderId + " -> " + locBuilder.toString() +
                " 当前库存: " + inventory.get(seatType));

        return LockResult.success(orderId, message, AppConfig.Business.LOCK_TIMEOUT_SECONDS);
    }


    // 3. 演示死锁 (循环等待)
    // 定义两把静态锁
    private static final Object lockA = new Object();
    private static final Object lockB = new Object();

    public LockResult processLockRequestDeadlock(PurchaseRequest request) {
        // 根据用户ID或随机数决定锁顺序
        // 假设 user1 先A后B，user2 先B后A
        boolean lockOrderNormal = request.getTerminalId().hashCode() % 2 == 0;

        System.out.println("💀 [死锁模式] 线程 " + Thread.currentThread().getName() + " 准备获取锁. 顺序: " + (lockOrderNormal ? "A->B" : "B->A"));

        try {
            if (lockOrderNormal) {
                synchronized (lockA) {
                    System.out.println("💀 线程 " + Thread.currentThread().getName() + " 持有 A, 等待 B...");
                    Thread.sleep(100); // 持有A睡一会，保证对方能拿到B
                    synchronized (lockB) {
                        System.out.println("💀 线程 " + Thread.currentThread().getName() + " 拿到 B, 执行成功");
                    }
                }
            } else {
                synchronized (lockB) {
                    System.out.println("💀 线程 " + Thread.currentThread().getName() + " 持有 B, 等待 A...");
                    Thread.sleep(100); // 持有B睡一会，保证对方能拿到A
                    synchronized (lockA) {
                        System.out.println("💀 线程 " + Thread.currentThread().getName() + " 拿到 A, 执行成功");
                    }
                }
            }
            // 如果没死锁（不可能），返回成功
            return LockResult.success(generateOrderId(), "死锁演示未生效(运气太好?)", 600);
        } catch (InterruptedException e) {
            return LockResult.failure("中断", ErrorCode.SYSTEM_ERROR.name());
        }
    }

    /**
     * 基础选座算法（非智能，用于冲突演示）
     * 原理：按顺序查找第一个空闲座位
     */
    private List<String> allocateBasicSeats(Train train, String seatType, int count) {
        List<String> result = new ArrayList<>();
        Set<String> taken = occupiedSeats.get(train.getTrainId());

        List<Integer> carriageList = getCarriagesByType(seatType);
        List<String> allColumns = getColumnsByType(seatType);

        // 简单的顺序查找：车厢→排→列
        for (int car : carriageList) {
            for (int row = 1; row <= train.getRowCount(); row++) {
                for (String col : allColumns) {
                    String seatId = String.format("%02d-%02d-%s", car, row, col);

                    // 🔴【关键】在冲突演示中，我们故意不立即检查占用状态
                    // 而是先"发现"座位，然后延迟，最后再检查
                    if (count == 1) {  // 单人选座简化处理
                        result.add(seatId);
                        return result;
                    }
                }
            }
        }

        return result;  // 空列表表示无可用座位
    }
}