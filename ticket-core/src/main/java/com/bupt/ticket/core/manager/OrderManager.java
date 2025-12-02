package com.bupt.ticket.core.manager;

import com.bupt.ticket.common.models.RefundResult;
import com.bupt.ticket.core.config.CoreConfig;
import com.bupt.ticket.common.models.Order;
import com.bupt.ticket.common.models.PurchaseRequest;
import com.bupt.ticket.common.constants.OrderStatus;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * 订单管理器
 * 负责订单生命周期管理、状态转换、查询统计等核心功能
 * 实现 T1-T5 状态转换的完整业务逻辑
 */
public class OrderManager {

    // ==================== 单例模式 ====================
    private static volatile OrderManager instance;

    public static OrderManager getInstance() {
        if (instance == null) {
            synchronized (OrderManager.class) {
                if (instance == null) {
                    instance = new OrderManager();
                }
            }
        }
        return instance;
    }

    // ==================== 核心数据结构 ====================

    // 订单存储：订单ID -> 订单信息
    private final ConcurrentHashMap<String, Order> orders = new ConcurrentHashMap<>();

    // 终端订单索引：终端ID -> 订单ID列表
    private final ConcurrentHashMap<String, Set<String>> terminalOrders = new ConcurrentHashMap<>();

    // 车次订单索引：车次ID -> 订单ID列表
    private final ConcurrentHashMap<String, Set<String>> trainOrders = new ConcurrentHashMap<>();

    // 状态订单索引：订单状态 -> 订单ID列表
    private final ConcurrentHashMap<OrderStatus, Set<String>> statusOrders = new ConcurrentHashMap<>();

    // 订单处理队列
    private final BlockingQueue<Order> orderQueue =
            new LinkedBlockingQueue<>(CoreConfig.Concurrency.ORDER_QUEUE_CAPACITY);

    // 统计计数器
    private final AtomicInteger totalOrders = new AtomicInteger(0);
    private final AtomicInteger completedOrders = new AtomicInteger(0);
    private final AtomicInteger cancelledOrders = new AtomicInteger(0);
    private final AtomicInteger timeoutOrders = new AtomicInteger(0);

    private final TicketManager ticketManager = TicketManager.getInstance();

    // 运行状态
    private volatile boolean isRunning = false;

    // ==================== 构造函数和初始化 ====================

    private OrderManager() {
        // 初始化状态索引
        for (OrderStatus status : OrderStatus.values()) {
            statusOrders.put(status, ConcurrentHashMap.newKeySet());
        }
    }

    /**
     * 启动订单管理器
     */
    public void start() {
        if (isRunning) {
            System.out.println("订单管理器已经在运行中");
            return;
        }

        isRunning = true;
        startOrderProcessor();
        System.out.println("订单管理器启动成功");
        System.out.println("初始状态: " + getManagerStatus());
    }

    /**
     * 停止订单管理器
     */
    public void stop() {
        isRunning = false;
        System.out.println("订单管理器已停止");
        System.out.println("最终统计: " + getManagerStatus());
    }

    // ==================== 订单创建和状态转换 ====================

    /**
     * 创建新订单（T1转换：就绪状态 -> 请求中）
     * @param terminalId 终端ID
     * @param request 购票请求
     * @return 创建的订单，如果创建失败返回null
     */
    public Order createOrder(String terminalId, PurchaseRequest request) {
        if (!isRunning) {
            System.out.println("订单管理器未运行，无法创建订单");
            return null;
        }

        try {
            // 生成订单ID
            String orderId = generateOrderId();

            // 创建订单对象
            Order order = new Order(orderId, terminalId, request);
            order.setStatus(OrderStatus.REQUESTING);

            // 存储订单
            if (storeOrder(order)) {
                System.out.println("创建订单成功: " + orderId + " 状态: " + order.getStatus());
                return order;
            } else {
                System.out.println("创建订单失败: " + orderId);
                return null;
            }

        } catch (Exception e) {
            System.err.println("创建订单异常: " + e.getMessage());
            return null;
        }
    }

    /**
     * 锁票成功，更新订单状态（T2转换：请求中 -> 待支付）
     * @param orderId 订单ID
     * @return 是否成功转换
     */
    public boolean lockSuccess(String orderId) {
        return transitionOrderStatus(orderId, OrderStatus.REQUESTING, OrderStatus.PENDING_PAYMENT,
                "锁票成功，等待支付");
    }

    /**
     * 确认支付成功（T3转换：待支付 -> 已支付）
     * @param orderId 订单ID
     * @param paymentId 支付ID
     * @return 是否成功转换
     */
    public boolean confirmPayment(String orderId, String paymentId) {
        Order order = orders.get(orderId);
        if (order == null) {
            System.out.println("确认支付失败，订单不存在: " + orderId);
            return false;
        }

        synchronized (order) {
            if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
                System.out.println("确认支付失败，订单状态不正确: " + orderId + " 状态: " + order.getStatus());
                return false;
            }

            // 检查是否超时
            if (order.isLockExpired()) {
                System.out.println("确认支付失败，订单已超时: " + orderId);
                return false;
            }

            // 更新订单状态
            order.setStatus(OrderStatus.PAID);
            order.setPayTime(LocalDateTime.now());
            order.setPaymentId(paymentId);

            // 更新索引
            updateOrderIndex(order, OrderStatus.PENDING_PAYMENT, OrderStatus.PAID);

            // 更新统计
            completedOrders.incrementAndGet();

            System.out.println("确认支付成功: " + orderId + " 支付ID: " + paymentId);
            return true;
        }
    }

    /**
     * 取消订单（T4转换：待支付 -> 已取消）
     * @param orderId 订单ID
     * @param reason 取消原因
     * @return 是否成功取消
     */
    public boolean cancelOrder(String orderId, String reason) {
        return transitionOrderStatus(orderId, OrderStatus.PENDING_PAYMENT, OrderStatus.CANCELLED,
                "订单取消: " + reason);
    }

    /**
     * 订单超时（T5转换：待支付 -> 已超时）
     * @param orderId 订单ID
     * @return 是否成功标记超时
     */
    public boolean timeoutOrder(String orderId) {
        boolean result = transitionOrderStatus(orderId, OrderStatus.PENDING_PAYMENT, OrderStatus.TIMEOUT,
                "锁票超时自动取消");
        if (result) {
            timeoutOrders.incrementAndGet();
        }
        return result;
    }

    /**
     * 通用的订单状态转换方法
     */
    private boolean transitionOrderStatus(String orderId, OrderStatus expectedStatus,
                                          OrderStatus newStatus, String operation) {
        Order order = orders.get(orderId);
        if (order == null) {
            System.out.println(operation + "失败，订单不存在: " + orderId);
            return false;
        }

        synchronized (order) {
            if (order.getStatus() != expectedStatus) {
                System.out.println(operation + "失败，订单状态不正确: " + orderId +
                        " 期望状态: " + expectedStatus + " 实际状态: " + order.getStatus());
                return false;
            }

            // 执行状态转换
            order.setStatus(newStatus);

            // 更新索引
            updateOrderIndex(order, expectedStatus, newStatus);

            // 更新统计
            if (newStatus == OrderStatus.CANCELLED) {
                cancelledOrders.incrementAndGet();
            }

            System.out.println(operation + "成功: " + orderId + " 新状态: " + newStatus);
            return true;
        }
    }

    // ==================== 订单查询方法 ====================

    /**
     * 根据订单ID查询订单
     * @param orderId 订单ID
     * @return 订单信息，如果不存在返回null
     */
    public Order getOrderById(String orderId) {
        return orders.get(orderId);
    }

    /**
     * 根据终端ID查询订单列表
     * @param terminalId 终端ID
     * @return 订单列表
     */
    public List<Order> getOrdersByTerminal(String terminalId) {
        Set<String> orderIds = terminalOrders.get(terminalId);
        if (orderIds == null) {
            return new ArrayList<>();
        }

        return orderIds.stream()
                .map(orders::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * 根据车次ID查询订单列表
     * @param trainId 车次ID
     * @return 订单列表
     */
    public List<Order> getOrdersByTrain(String trainId) {
        Set<String> orderIds = trainOrders.get(trainId);
        if (orderIds == null) {
            return new ArrayList<>();
        }

        return orderIds.stream()
                .map(orders::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * 根据状态查询订单列表
     * @param status 订单状态
     * @return 订单列表
     */
    public List<Order> getOrdersByStatus(OrderStatus status) {
        Set<String> orderIds = statusOrders.get(status);
        if (orderIds == null) {
            return new ArrayList<>();
        }

        return orderIds.stream()
                .map(orders::get)
                .filter(Objects::nonNull)
                .collect(Collectors.toList());
    }

    /**
     * 获取所有订单列表
     * @return 所有订单列表
     */
    public List<Order> getAllOrders() {
        return new ArrayList<>(orders.values());
    }

    /**
     * 查询超时订单列表
     * @return 超时的订单列表
     */
    public List<Order> getExpiredOrders() {
        return getOrdersByStatus(OrderStatus.PENDING_PAYMENT).stream()
                .filter(Order::isLockExpired)
                .collect(Collectors.toList());
    }

    // ==================== 统计和监控方法 ====================

    /**
     * 获取订单统计信息
     * @return 统计信息映射
     */
    public Map<String, Object> getOrderStatistics() {
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalOrders", totalOrders.get());
        stats.put("completedOrders", completedOrders.get());
        stats.put("cancelledOrders", cancelledOrders.get());
        stats.put("timeoutOrders", timeoutOrders.get());
        stats.put("activeOrders", getOrdersByStatus(OrderStatus.PENDING_PAYMENT).size());

        // 各状态订单数量
        for (OrderStatus status : OrderStatus.values()) {
            stats.put(status.name() + "Count", getOrdersByStatus(status).size());
        }

        return stats;
    }

    /**
     * 获取管理器状态信息
     */
    public String getManagerStatus() {
        Map<String, Object> stats = getOrderStatistics();
        return String.format(
                "总订单:%d, 完成:%d, 取消:%d, 超时:%d, 待支付:%d, 队列:%d",
                stats.get("totalOrders"),
                stats.get("completedOrders"),
                stats.get("cancelledOrders"),
                stats.get("timeoutOrders"),
                stats.get("activeOrders"),
                orderQueue.size()
        );
    }

    // ==================== 内部方法 ====================

    /**
     * 存储订单到所有索引中
     */
    private boolean storeOrder(Order order) {
        String orderId = order.getOrderId();

        // 存储到主订单表
        if (orders.putIfAbsent(orderId, order) != null) {
            return false; // 订单ID冲突
        }

        // 更新终端索引
        terminalOrders.computeIfAbsent(order.getTerminalId(), k -> ConcurrentHashMap.newKeySet())
                .add(orderId);

        // 更新车次索引
        if (order.getRequest() != null && order.getRequest().getTrainId() != null) {
            trainOrders.computeIfAbsent(order.getRequest().getTrainId(), k -> ConcurrentHashMap.newKeySet())
                    .add(orderId);
        }

        // 更新状态索引
        statusOrders.get(order.getStatus()).add(orderId);

        // 更新统计
        totalOrders.incrementAndGet();

        return true;
    }

    /**
     * 更新订单索引（状态转换时调用）
     */
    private void updateOrderIndex(Order order, OrderStatus oldStatus, OrderStatus newStatus) {
        String orderId = order.getOrderId();

        // 更新状态索引
        Set<String> oldSet = statusOrders.get(oldStatus);
        Set<String> newSet = statusOrders.get(newStatus);

        if (oldSet != null) {
            oldSet.remove(orderId);
        }
        if (newSet != null) {
            newSet.add(orderId);
        }
    }

    /**
     * 生成唯一订单ID
     */
    private String generateOrderId() {
        return "ORD_" + System.currentTimeMillis() + "_" +
                ThreadLocalRandom.current().nextInt(1000, 9999);
    }

    /**
     * 启动订单处理线程
     */
    private void startOrderProcessor() {
        Thread processorThread = new Thread(() -> {
            System.out.println("启动订单处理器");

            while (isRunning || !orderQueue.isEmpty()) {
                try {
                    // 从队列获取订单进行处理
                    Order order = orderQueue.poll(1, TimeUnit.SECONDS);
                    if (order != null) {
                        processOrder(order);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    System.err.println("订单处理异常: " + e.getMessage());
                }
            }

            System.out.println("订单处理器已停止");
        });

        processorThread.setDaemon(true);
        processorThread.setName("Order-Processor");
        processorThread.start();
    }

    /**
     * 处理单个订单
     */
    private void processOrder(Order order) {
        // 这里可以处理订单的异步操作
        // 比如：发送通知、记录日志等
        System.out.println("处理订单: " + order.getOrderId() + " 状态: " + order.getStatus());
    }

    /**
     * 清理过期订单数据（可选功能）
     */
    public void cleanupExpiredData(int days) {
        LocalDateTime threshold = LocalDateTime.now().minusDays(days);
        int cleanedCount = 0;

        for (Order order : orders.values()) {
            // 只清理已完成或取消的旧订单
            if ((order.getStatus() == OrderStatus.PAID ||
                    order.getStatus() == OrderStatus.CANCELLED ||
                    order.getStatus() == OrderStatus.TIMEOUT) &&
                    order.getCreateTime().isBefore(threshold)) {

                // 从所有索引中移除
                removeOrderFromIndex(order);
                orders.remove(order.getOrderId());
                cleanedCount++;
            }
        }

        if (cleanedCount > 0) {
            System.out.println("清理过期订单数据: " + cleanedCount + " 条");
        }
    }

    public RefundResult processRefund(String orderId) {
        Order order = orders.get(orderId);
        if (order == null) return new RefundResult(false, "订单不存在");

        synchronized (order) {
            if (order.getStatus() != OrderStatus.PAID) {
                return new RefundResult(false, "当前状态不可退票: " + order.getStatus());
            }

            // 释放座位
            boolean released = ticketManager.releaseSeatsForRefund(order);

            // 更新状态
            order.setStatus(OrderStatus.REFUNDED);

            RefundResult res = new RefundResult(true, "退票成功");
            res.setRefundId("REF-" + System.currentTimeMillis());
            res.setRefundAmount(order.getTotalAmount() * 0.8);
            System.out.println("✅ 订单退票成功: " + orderId + (released ? " (座位已释放)" : ""));
            return res;
        }
    }

    // 【新增】查询可退票订单
    public List<Order> getRefundableOrders(String terminalId) {
        return orders.values().stream()
                .filter(o -> o.getStatus() == OrderStatus.PAID)
                .filter(o -> terminalId == null || terminalId.equals(o.getTerminalId()))
                .collect(Collectors.toList());
    }

    /**
     * 从所有索引中移除订单
     */
    private void removeOrderFromIndex(Order order) {
        String orderId = order.getOrderId();

        // 从终端索引移除
        Set<String> terminalOrderSet = terminalOrders.get(order.getTerminalId());
        if (terminalOrderSet != null) {
            terminalOrderSet.remove(orderId);
            if (terminalOrderSet.isEmpty()) {
                terminalOrders.remove(order.getTerminalId());
            }
        }

        // 从车次索引移除
        if (order.getRequest() != null && order.getRequest().getTrainId() != null) {
            Set<String> trainOrderSet = trainOrders.get(order.getRequest().getTrainId());
            if (trainOrderSet != null) {
                trainOrderSet.remove(orderId);
                if (trainOrderSet.isEmpty()) {
                    trainOrders.remove(order.getRequest().getTrainId());
                }
            }
        }

        // 从状态索引移除
        Set<String> statusOrderSet = statusOrders.get(order.getStatus());
        if (statusOrderSet != null) {
            statusOrderSet.remove(orderId);
        }
    }

    /**
     * 事件监听：处理新订单创建事件
     * @param order 新创建的订单
     * @return 是否处理成功
     */
    public boolean onOrderCreated(Order order) {
        if (order == null || order.getOrderId() == null) {
            System.err.println("❌ OrderManager: 接收到空订单创建事件");
            return false;
        }

        String orderId = order.getOrderId();
        String terminalId = order.getTerminalId(); // 🔧 重要：获取终端ID

        // 检查订单是否已存在（避免重复）
        if (orders.containsKey(orderId)) {
            System.out.println("⚠️ OrderManager: 订单已存在，跳过创建 - " + orderId);
            return true; // 不算错误，返回成功
        }

        try {
            // 使用现有的存储逻辑
            boolean storeSuccess = storeOrder(order);

            if (storeSuccess) {
                System.out.println("✅ OrderManager: 成功处理订单创建事件 - " + orderId + " 终端: " + terminalId);

                // 🔧 重要：验证终端索引是否正确创建
                Set<String> terminalOrderSet = terminalOrders.get(terminalId);
                if (terminalOrderSet != null && terminalOrderSet.contains(orderId)) {
                    System.out.println("✅ OrderManager: 终端索引验证成功 - " + terminalId + " -> " + orderId);
                } else {
                    System.err.println("❌ OrderManager: 终端索引创建失败 - " + terminalId);
                }

                return true;
            } else {
                System.err.println("❌ OrderManager: 存储订单失败 - " + orderId);
                return false;
            }

        } catch (Exception e) {
            System.err.println("❌ OrderManager: 处理订单创建事件异常 - " + e.getMessage());
            return false;
        }
    }

    /**
     * 事件监听：处理订单状态更新事件
     * @param orderId 订单ID
     * @param oldStatus 旧状态
     * @param newStatus 新状态
     * @return 是否处理成功
     */
    public boolean onOrderStatusUpdated(String orderId, OrderStatus oldStatus, OrderStatus newStatus) {
        if (orderId == null) {
            return false;
        }

        Order order = orders.get(orderId);
        if (order == null) {
            System.err.println("❌ OrderManager: 状态更新失败，订单不存在 - " + orderId);
            return false;
        }

        try {
            // 更新订单状态
            order.setStatus(newStatus);

            // 更新状态索引
            updateOrderIndex(order, oldStatus, newStatus);

            // 特殊状态的特殊处理
            if (newStatus == OrderStatus.PAID) {
                order.setPayTime(LocalDateTime.now());
                completedOrders.incrementAndGet();
            } else if (newStatus == OrderStatus.TIMEOUT) {
                timeoutOrders.incrementAndGet();
            } else if (newStatus == OrderStatus.CANCELLED) {
                cancelledOrders.incrementAndGet();
            }

            System.out.println("✅ OrderManager: 状态更新成功 - " + orderId +
                    " [" + oldStatus + " → " + newStatus + "]");
            return true;

        } catch (Exception e) {
            System.err.println("❌ OrderManager: 状态更新事件处理异常 - " + e.getMessage());
            return false;
        }
    }
}