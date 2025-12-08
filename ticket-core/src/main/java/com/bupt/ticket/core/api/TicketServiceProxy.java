package com.bupt.ticket.core.api;

import com.bupt.ticket.core.service.TicketService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.*;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.common.exception.TicketSystemException;
import com.bupt.ticket.core.socket.ClientHandler;
import com.fasterxml.jackson.core.type.TypeReference;

import java.io.*;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 票务服务代理 - 通过Socket与远程票务服务通信
 */
public class TicketServiceProxy implements TicketService {
    private final String host;
    private final int port;
    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;
    private final ConcurrentHashMap<String, Object> pendingRequests = new ConcurrentHashMap<>();

    private static final int CONNECTION_TIMEOUT = 5000;
    private static final int RESPONSE_TIMEOUT = 30000;

    public TicketServiceProxy(String host, int port) {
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
                throw new TicketSystemException(ErrorCode.NETWORK_ERROR, "无法连接到票务服务: " + e.getMessage());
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

                        // 检查错误响应
                        if (response.isError()) {
                            throw new TicketSystemException(ErrorCode.SYSTEM_ERROR,
                                    "服务端错误: " + response.getData());
                        }

                        // 验证请求ID匹配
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
    public void addOrUpdateTrain(Train train) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.SYNC_TRAIN_INFO, train);
        sendRequest(request);
    }

    @Override
    public Train getTrainInventory(String trainId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_TRAIN_INVENTORY, trainId);
        SocketMessage response = sendRequest(request);
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()), Train.class);
    }

    @Override
    public List<Train> getAllTrains() throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_TRAIN_LIST, null);
        SocketMessage response = sendRequest(request);
        // 修复：使用TypeReference处理List<Train>类型
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()),
                new TypeReference<List<Train>>() {});
    }

    @Override
    public boolean hasAvailableSeats(String trainId, String seatType, int count) throws TicketSystemException {
        PurchaseRequest checkRequest = new PurchaseRequest();
        checkRequest.setTrainId(trainId);
        checkRequest.setSeatType(seatType);
        checkRequest.setPassengerCount(count);

        SocketMessage request = new SocketMessage(MessageType.LOCK_TICKET_REQUEST, checkRequest);
        try {
            sendRequest(request);
            return true;
        } catch (TicketSystemException e) {
            if (e.getErrorCode() == ErrorCode.TICKET_NOT_AVAILABLE) {
                return false;
            }
            throw e;
        }
    }

    @Override
    public boolean submitPurchaseRequest(PurchaseRequest request) throws TicketSystemException {
        SocketMessage socketMsg = new SocketMessage(MessageType.LOCK_TICKET_REQUEST, request);
        SocketMessage response = sendRequest(socketMsg);
        return response.getData() != null;
    }

    @Override
    public LockResult processLockRequest(PurchaseRequest request) throws TicketSystemException {
        SocketMessage socketMsg = new SocketMessage(MessageType.LOCK_TICKET_REQUEST, request);
        SocketMessage response = sendRequest(socketMsg);
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()), LockResult.class);
    }

    @Override
    public boolean confirmPayment(String orderId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.CONFIRM_PURCHASE, orderId);
        SocketMessage response = sendRequest(request);
        return Boolean.TRUE.equals(response.getData());
    }

    @Override
    public boolean cancelOrder(String orderId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.CANCEL_ORDER, orderId);
        SocketMessage response = sendRequest(request);
        return Boolean.TRUE.equals(response.getData());
    }

    @Override
    public Order queryOrderStatus(String orderId) throws TicketSystemException {
        SocketMessage request = new SocketMessage(MessageType.QUERY_ORDER_STATUS, orderId);
        SocketMessage response = sendRequest(request);
        return JsonUtils.fromJson(JsonUtils.toJson(response.getData()), Order.class);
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

    @Override
    public List<ClientHandler> getConnectedClients() {
        return List.of();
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
}