package com.bupt.ticket.core.api;

import com.bupt.ticket.core.service.OrderService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.*;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.exception.TicketSystemException;
import com.fasterxml.jackson.core.type.TypeReference;

import java.io.*;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
/**
 * 订单服务代理 - 通过Socket与远程订单服务通信
 */
public class OrderServiceProxy implements OrderService {
    private final String host;
    private final int port;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private static final int CONNECTION_TIMEOUT = 5000;
    private static final int RESPONSE_TIMEOUT = 30000;

    public OrderServiceProxy(String host, int port) {
        this.host = host;
        this.port = port;
    }

    private void ensureConnected() throws TicketSystemException {
        if (socket == null || socket.isClosed() || !socket.isConnected()) {
            try {
                socket = new Socket(host, port);
                socket.setSoTimeout(CONNECTION_TIMEOUT);
                out = new PrintWriter(socket.getOutputStream(), true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            } catch (IOException e) {
                throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "无法连接到订单服务: " + e.getMessage());
            }
        }
    }

    private SocketMessage sendRequest(SocketMessage request) throws TicketSystemException {
        ensureConnected();

        try {
            // 发送请求
            String requestJson = JsonUtils.toJson(request);
            out.println(requestJson);

            // 等待响应
            long startTime = System.currentTimeMillis();
            while (System.currentTimeMillis() - startTime < RESPONSE_TIMEOUT) {
                if (in.ready()) {
                    String responseJson = in.readLine();
                    if (responseJson != null) {
                        SocketMessage response = JsonUtils.fromJson(responseJson, SocketMessage.class);

                        if (response.isError()) {
                            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR,
                                    "服务端错误: " + response.getData());
                        }

                        if (request.getRequestId().equals(response.getRequestId())) {
                            return response;
                        }
                    }
                }
                try {
                    TimeUnit.MILLISECONDS.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "请求被中断");
                }
            }

            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR, "请求超时");

        } catch (IOException e) {
            throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "网络通信错误: " + e.getMessage());
        }
    }

    @Override
    public Order createOrder(String terminalId, PurchaseRequest request) throws TicketSystemException {
        CreateOrderRequest createRequest = new CreateOrderRequest(terminalId, request);
        SocketMessage socketMsg = new SocketMessage(MessageType.LOCK_TICKET_REQUEST, createRequest);
        SocketMessage response = sendRequest(socketMsg);
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()), Order.class);
    }

    @Override
    public boolean lockSuccess(String orderId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.CONFIRM_PURCHASE, orderId);
        SocketMessage response = sendRequest(request);
        return Boolean.TRUE.equals(response.getData());
    }

    @Override
    public boolean confirmPayment(String orderId, String paymentId) throws TicketSystemException {
        PaymentRequest paymentRequest = new PaymentRequest(orderId, paymentId);
        SocketMessage request = new SocketMessage(MessageType.CONFIRM_PURCHASE, paymentRequest);
        SocketMessage response = sendRequest(request);
        return Boolean.TRUE.equals(response.getData());
    }

    @Override
    public boolean cancelOrder(String orderId, String reason) throws TicketSystemException {
        CancelRequest cancelRequest = new CancelRequest(orderId, reason);
        SocketMessage request = new SocketMessage(MessageType.CANCEL_ORDER, cancelRequest);
        SocketMessage response = sendRequest(request);
        return Boolean.TRUE.equals(response.getData());
    }

    @Override
    public boolean timeoutOrder(String orderId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.CANCEL_ORDER,
                new TimeoutRequest(orderId, "锁票超时"));
        SocketMessage response = sendRequest(request);
        return Boolean.TRUE.equals(response.getData());
    }

    @Override
    public Order getOrderById(String orderId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_ORDER_STATUS, orderId);
        SocketMessage response = sendRequest(request);
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()), Order.class);
    }

    @Override
    public List<Order> getOrdersByTerminal(String terminalId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_ORDER_STATUS,
                new TerminalQuery(terminalId));
        SocketMessage response = sendRequest(request);
        // 修复：使用TypeReference处理List<Order>类型
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()),
                new TypeReference<List<Order>>() {});
    }

    @Override
    public List<Order> getOrdersByTrain(String trainId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_ORDER_STATUS,
                new TrainQuery(trainId));
        SocketMessage response = sendRequest(request);
        // 修复：使用TypeReference处理List<Order>类型
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()),
                new TypeReference<List<Order>>() {});
    }

    @Override
    public List<Order> getOrdersByStatus(OrderStatus status) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_ORDER_STATUS,
                new StatusQuery(status));
        SocketMessage response = sendRequest(request);
        // 修复：使用TypeReference处理List<Order>类型
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()),
                new TypeReference<List<Order>>() {});
    }

    @Override
    public List<Order> getExpiredOrders() throws TicketSystemException {
        return getOrdersByStatus(OrderStatus.TIMEOUT);
    }

    @Override
    public Map<String, Object> getOrderStatistics() throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_ORDER_STATUS, "statistics");
        SocketMessage response = sendRequest(request);
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()), Map.class);
    }

    @Override
    public String getServiceStatus() {
        try {
            SocketMessage request = new SocketMessage(MessageType.HEARTBEAT, "status_check");
            SocketMessage response = sendRequest(request);
            return "CONNECTED - " + (response.getData() != null ? response.getData().toString() : "active");
        } catch (TicketSystemException e) {
            return "DISCONNECTED - " + e.getMessage();
        }
    }

    public void disconnect() {
        try {
            if (out != null) out.close();
            if (in != null) in.close();
            if (socket != null) socket.close();
        } catch (IOException e) {
            // 忽略关闭时的异常
        }
    }

    // 内部请求类
    private static class CreateOrderRequest {
        public String terminalId;
        public PurchaseRequest request;

        public CreateOrderRequest(String terminalId, PurchaseRequest request) {
            this.terminalId = terminalId;
            this.request = request;
        }
    }

    private static class PaymentRequest {
        public String orderId;
        public String paymentId;

        public PaymentRequest(String orderId, String paymentId) {
            this.orderId = orderId;
            this.paymentId = paymentId;
        }
    }

    private static class CancelRequest {
        public String orderId;
        public String reason;

        public CancelRequest(String orderId, String reason) {
            this.orderId = orderId;
            this.reason = reason;
        }
    }

    private static class TimeoutRequest {
        public String orderId;
        public String reason;

        public TimeoutRequest(String orderId, String reason) {
            this.orderId = orderId;
            this.reason = reason;
        }
    }

    private static class TerminalQuery {
        public String terminalId;

        public TerminalQuery(String terminalId) {
            this.terminalId = terminalId;
        }
    }

    private static class TrainQuery {
        public String trainId;

        public TrainQuery(String trainId) {
            this.trainId = trainId;
        }
    }

    private static class StatusQuery {
        public OrderStatus status;

        public StatusQuery(OrderStatus status) {
            this.status = status;
        }
    }
}