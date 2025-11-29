package com.bupt.ticket.terminal.socket;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.config.NetworkConfig;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.terminal.config.TerminalConfig;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Socket通信适配器 - 修复Mock模式 + 长连接支持
 */
public class TerminalServiceSocketAdapter {
    private String host;
    private int port;
    private boolean useMockMode;

    private Map<String, Order> mockOrders; // Mock订单存储
    private Map<String, Train> mockTrains; // Mock车次存储

    // 🔧 新增：长连接相关字段
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private boolean connected = false;

    // 🔧 修改构造函数：移除参数，使用NetworkConfig
    public TerminalServiceSocketAdapter() {
        this.useMockMode = NetworkConfig.useMock();

        if (!this.useMockMode) {
            // 使用NetworkConfig获取动态配置
            this.host = NetworkConfig.getCoreServerHost();
            this.port = NetworkConfig.getCoreServerPort();

            try {
                connect();
            } catch (IOException e) {
                System.err.println("❌ 初始连接失败: " + e.getMessage());
            }
        } else {
            // Mock模式初始化
            this.host = "localhost"; // Mock模式下不需要真实连接
            this.port = AppConfig.Socket.CORE_PORT;
            this.mockOrders = new HashMap<>();
            this.mockTrains = new HashMap<>();
            initializeMockData();
        }
    }

    public TerminalServiceSocketAdapter(String host, int port, boolean useMockMode) {
        this.host = host;
        this.port = port;
        this.useMockMode = useMockMode;
        this.mockOrders = new HashMap<>();
        this.mockTrains = new HashMap<>();
        initializeMockData();

        if (!this.useMockMode) {
            try {
                connect();
            } catch (IOException e) {
                System.err.println("❌ 初始连接失败: " + e.getMessage());
            }
        }
    }

    /**
     * 🔧 新增：建立长连接
     */
    public void connect() throws IOException {
        if (connected) {
            System.out.println("⚠️ 连接已建立，跳过重复连接");
            return;
        }

        int retryCount = 0;
        final int maxRetries = 3;
        final long retryInterval = 2000; // 2秒重试间隔

        while (retryCount < maxRetries) {
            try {
                System.out.println("🔗 尝试连接服务器: " + host + ":" + port + " (尝试 " + (retryCount + 1) + "/" + maxRetries + ")");

                this.socket = new Socket();
                this.socket.connect(new InetSocketAddress(host, port), AppConfig.Socket.TIMEOUT_MS);
                this.socket.setSoTimeout(5000); // 5秒读取超时

                this.out = new PrintWriter(
                        new OutputStreamWriter(socket.getOutputStream(), "UTF-8"), true);
                this.in = new BufferedReader(
                        new InputStreamReader(socket.getInputStream(), "UTF-8"));
                this.connected = true;

                System.out.println("✅ 连接建立成功: " + host + ":" + port);
                return;

            } catch (IOException e) {
                retryCount++;
                this.connected = false;

                if (retryCount < maxRetries) {
                    System.err.println("❌ 连接失败，" + retryInterval + "ms后重试... (" + e.getMessage() + ")");
                    try {
                        Thread.sleep(retryInterval);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new IOException("连接重试被中断", ie);
                    }
                } else {
                    System.err.println("❌ 连接失败，已达最大重试次数: " + e.getMessage());
                    throw e;
                }
            }
        }
    }

    /**
     * 🔧 新增：断开连接
     */
    public void disconnect() {
        try {
            if (in != null) {
                in.close();
                in = null;
            }
            if (out != null) {
                out.close();
                out = null;
            }
            if (socket != null && !socket.isClosed()) {
                socket.close();
                socket = null;
            }
            connected = false;
            System.out.println("🔌 断开长连接");
        } catch (IOException e) {
            System.err.println("❌ 断开连接时出错: " + e.getMessage());
        }
    }

    /**
     * 🔧 新增：重新连接
     */
    public boolean reconnect() {
        System.out.println("🔄 尝试重新连接...");
        disconnect(); // 先清理旧连接
        try {
            connect();
            return true;
        } catch (IOException e) {
            System.err.println("❌ 重新连接失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 🔧 新增：检查连接状态
     */
    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed() && socket.isConnected();
    }

    // 🔧 修改sendRequest方法，移除TerminalConfig依赖
    public SocketMessage sendRequest(SocketMessage request) throws IOException {
        if (useMockMode) {
            return createMockResponse(request);
        }

        // 🔧 增强：检查连接状态，必要时重连
        if (!isConnected()) {
            System.out.println("🔄 连接已断开，尝试重新连接...");
            if (!reconnect()) {
                throw new IOException("无法重新连接到服务器: " + host + ":" + port);
            }
        }

        try {
            String requestJson = JsonUtils.toJson(request);
            System.out.println("📤 发送请求到 " + host + ":" + port + " - 类型: " + request.getType());
            out.println(requestJson);

            String responseJson = in.readLine();
            if (responseJson == null) {
                throw new IOException("服务器无响应，连接可能已断开");
            }

            SocketMessage response = JsonUtils.fromJson(responseJson, SocketMessage.class);
            System.out.println("📥 收到响应: " + response.getType());
            return response;

        } catch (SocketTimeoutException e) {
            System.err.println("⏰ 读取响应超时");
            throw new IOException("读取响应超时", e);
        } catch (IOException e) {
            connected = false; // 标记连接断开
            System.err.println("❌ 通信异常: " + e.getMessage());
            throw e;
        }
    }


    /**
     * 初始化Mock数据
     */
    private void initializeMockData() {
        // 初始化Mock车次数据
        List<Train> trains = createMockTrains();
        for (Train train : trains) {
            mockTrains.put(train.getTrainId(), train);
        }
    }

    /**
     * 创建Mock响应 - 修复版本，支持状态更新
     */
    private SocketMessage createMockResponse(SocketMessage request) {
        try {
            System.out.println("🎯 收到Mock请求 - 类型: " + request.getType() + ", 来源: " + request.getSource());

            Object responseData = null;

            switch (request.getType()) {
                case TERMINAL_REGISTER:
                    responseData = true;
                    break;

                case QUERY_TRAIN_LIST:
                case QUERY_TRAINS_BY_DATE:
                    responseData = new ArrayList<>(mockTrains.values());
                    break;

                case LOCK_TICKET_REQUEST:
                    responseData = createMockLockResult(request);
                    break;

                case CONFIRM_PURCHASE:
                    System.out.println("💰 处理Mock支付确认请求");
                    responseData = processMockPayment(request);
                    break;

                case QUERY_ORDER_STATUS:
                    responseData = getMockOrderStatus(request);
                    break;

                case QUERY_ORDERS_BY_TERMINAL:
                    responseData = getMockOrdersByTerminal(request);
                    break;

                case CANCEL_ORDER:
                    responseData = processMockCancel(request);
                    break;

                case HEARTBEAT:
                    responseData = true;
                    break;

                case TERMINAL_UNREGISTER:
                    responseData = true;
                    break;

                default:
                    responseData = "Mock Response for: " + request.getType();
            }

            System.out.println("🔧 Mock响应 - 类型: " + request.getType() + ", 数据: " + responseData);
            return request.createResponse(responseData);

        } catch (Exception e) {
            System.err.println("❌ Mock响应创建失败: " + e.getMessage());
            e.printStackTrace();
            return request.createErrorResponse("Mock处理失败: " + e.getMessage());
        }
    }

    /**
     * 创建Mock车次数据
     */
    private List<Train> createMockTrains() {
        List<Train> trains = new ArrayList<>();

        // 创建几个模拟车次
        Train train1 = new Train("G101", "北京", "上海");
        train1.setTrainName("京沪高铁");
        train1.setDepartureTime("08:00");
        train1.setArrivalTime("12:30");
        train1.setBasePrice(553.0);
        Map<String, Integer> seats1 = new HashMap<>();
        seats1.put("二等座", 50);
        seats1.put("一等座", 20);
        seats1.put("商务座", 5);
        train1.setSeatInventory(seats1);
        trains.add(train1);

        Train train2 = new Train("G201", "北京", "广州");
        train2.setTrainName("京广高铁");
        train2.setDepartureTime("09:30");
        train2.setArrivalTime("17:45");
        train2.setBasePrice(862.0);
        Map<String, Integer> seats2 = new HashMap<>();
        seats2.put("二等座", 40);
        seats2.put("一等座", 15);
        seats2.put("商务座", 3);
        train2.setSeatInventory(seats2);
        trains.add(train2);

        Train train3 = new Train("D301", "上海", "南京");
        train3.setTrainName("沪宁动车");
        train3.setDepartureTime("14:20");
        train3.setArrivalTime("15:45");
        train3.setBasePrice(139.5);
        Map<String, Integer> seats3 = new HashMap<>();
        seats3.put("二等座", 100);
        seats3.put("一等座", 30);
        train3.setSeatInventory(seats3);
        trains.add(train3);

        return trains;
    }

    /**
     * 创建Mock锁票结果
     */
    private LockResult createMockLockResult(SocketMessage request) {
        try {
            PurchaseRequest purchaseRequest = (PurchaseRequest) request.getData();
            String orderId = "MOCK_ORDER_" + System.currentTimeMillis(); // 使用更明确的订单号格式

            // 创建订单并保存
            Order order = new Order(orderId, purchaseRequest.getTerminalId(), purchaseRequest);
            order.setStatus(OrderStatus.PENDING_PAYMENT);
            order.setLockTimeout(LocalDateTime.now().plusMinutes(15)); // 15分钟支付时间
            mockOrders.put(orderId, order);

            System.out.println("✅ Mock锁票成功 - 订单ID: " + orderId);

            LockResult lockResult = LockResult.success(orderId, "锁票成功", 900); // 15分钟 = 900秒
            System.out.println("🔍 LockResult内容: " +
                    "success=" + lockResult.isSuccess() +
                    ", orderId=" + lockResult.getOrderId() +
                    ", duration=" + lockResult.getLockDuration());

            return lockResult;

        } catch (Exception e) {
            System.err.println("❌ Mock锁票失败: " + e.getMessage());
            return LockResult.failure("锁票失败: " + e.getMessage(), "MOCK_ERROR");
        }
    }

    /**
     * 处理Mock支付 - 修复版本
     */
    private boolean processMockPayment(SocketMessage request) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> paymentData = (Map<String, String>) request.getData();
            String orderId = paymentData.get("orderId");

            System.out.println("💰 Mock支付处理开始 - 订单ID: " + orderId);

            Order order = mockOrders.get(orderId);
            if (order == null) {
                System.err.println("❌ Mock支付失败 - 订单不存在: " + orderId);
                return false;
            }

            // 检查订单状态是否允许支付
            if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
                System.err.println("❌ Mock支付失败 - 订单状态不允许支付: " + orderId + ", 状态: " + order.getStatus());
                return false;
            }

            // 检查是否已超时
            if (order.isLockExpired()) {
                System.err.println("❌ Mock支付失败 - 订单已超时: " + orderId);
                order.setStatus(OrderStatus.TIMEOUT);
                return false;
            }

            // 更新订单状态为已支付
            order.setStatus(OrderStatus.PAID);
            order.setPayTime(LocalDateTime.now());
            order.setPaymentId("MOCK_PAY_" + System.currentTimeMillis());

            // 更新车票库存
            updateSeatInventory(order);

            System.out.println("✅ Mock支付成功 - 订单ID: " + orderId +
                    ", 状态: " + order.getStatus() +
                    ", 支付时间: " + order.getPayTime());

            // 确保状态已保存
            mockOrders.put(orderId, order);
            return true;

        } catch (Exception e) {
            System.err.println("❌ Mock支付处理失败: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    /**
     * 更新车票库存
     */
    private void updateSeatInventory(Order order) {
        try {
            PurchaseRequest request = order.getRequest();
            Train train = mockTrains.get(request.getTrainId());

            if (train != null) {
                Map<String, Integer> seatInventory = train.getSeatInventory();
                String seatType = request.getSeatType();
                int passengerCount = request.getPassengerCount();

                Integer currentStock = seatInventory.get(seatType);
                if (currentStock != null && currentStock >= passengerCount) {
                    seatInventory.put(seatType, currentStock - passengerCount);
                    System.out.println("📊 更新库存 - 车次:" + train.getTrainId() +
                            ", 席位:" + seatType +
                            ", 减少:" + passengerCount +
                            ", 剩余:" + seatInventory.get(seatType));
                }
            }
        } catch (Exception e) {
            System.err.println("⚠️ 更新库存失败: " + e.getMessage());
        }
    }

    /**
     * 获取Mock订单状态
     */
    private Order getMockOrderStatus(SocketMessage request) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> queryData = (Map<String, String>) request.getData();
            String orderId = queryData.get("orderId");

            Order order = mockOrders.get(orderId);
            if (order == null) {
                System.err.println("❌ Mock查询订单失败 - 订单不存在: " + orderId);
                // 返回一个默认的未找到订单
                return createNotFoundOrder(orderId);
            }

            System.out.println("🔍 Mock查询订单 - 订单ID: " + orderId + ", 状态: " + order.getStatus());
            return order;

        } catch (Exception e) {
            System.err.println("❌ Mock查询订单失败: " + e.getMessage());
            return createNotFoundOrder("UNKNOWN");
        }
    }

    /**
     * 获取终端的所有Mock订单
     */
    private List<Order> getMockOrdersByTerminal(SocketMessage request) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> queryData = (Map<String, String>) request.getData();
            String terminalId = queryData.get("terminalId");

            List<Order> terminalOrders = new ArrayList<>();
            for (Order order : mockOrders.values()) {
                if (terminalId.equals(order.getTerminalId())) {
                    terminalOrders.add(order);
                }
            }

            System.out.println("🔍 Mock查询终端订单 - 终端: " + terminalId + ", 数量: " + terminalOrders.size());
            return terminalOrders;

        } catch (Exception e) {
            System.err.println("❌ Mock查询终端订单失败: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * 处理Mock取消订单
     */
    private boolean processMockCancel(SocketMessage request) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> cancelData = (Map<String, String>) request.getData();
            String orderId = cancelData.get("orderId");

            Order order = mockOrders.get(orderId);
            if (order == null) {
                System.err.println("❌ Mock取消订单失败 - 订单不存在: " + orderId);
                return false;
            }

            if (order.canBeCancelled()) {
                order.setStatus(OrderStatus.CANCELLED);
                System.out.println("✅ Mock取消订单成功 - 订单ID: " + orderId);
                return true;
            } else {
                System.err.println("❌ Mock取消订单失败 - 订单不可取消: " + orderId + ", 状态: " + order.getStatus());
                return false;
            }

        } catch (Exception e) {
            System.err.println("❌ Mock取消订单处理失败: " + e.getMessage());
            return false;
        }
    }

    /**
     * 创建未找到的订单
     */
    private Order createNotFoundOrder(String orderId) {
        Order notFoundOrder = new Order();
        notFoundOrder.setOrderId(orderId);
        notFoundOrder.setStatus(OrderStatus.CANCELLED);
        return notFoundOrder;
    }
}