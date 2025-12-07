package com.bupt.ticket.source.service;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.source.config.SourceConfig;
import com.bupt.ticket.source.socket.SourceServiceSocketAdapter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SourceServiceImpl implements SourceService {
    private final Map<String, Train> trains;

    // 核心实时数据（实际余票）
    private final Map<String, Train> realTimeTrainCache;
    private boolean connectedToCore;
    private int syncedTrainCount;
    private SourceServiceSocketAdapter socketAdapter;

    // 库存限制常量
    private static final int MAX_SEAT_COUNT = 200;
    private static final int MIN_SEAT_COUNT = 0;

    public SourceServiceImpl(SourceServiceSocketAdapter socketAdapter) {
        this.trains = new ConcurrentHashMap<>();
        this.realTimeTrainCache = new ConcurrentHashMap<>();
        this.connectedToCore = false;
        this.syncedTrainCount = 0;
        this.socketAdapter = socketAdapter;
    }

    // ==================== 1. 实时数据同步接口实现 (补全部分) ====================

    @Override
    public void fetchRealTimeDataFromCore() {
        if (socketAdapter == null || !socketAdapter.isConnectedToCore()) {
            return;
        }

        try {
            // 发送查询请求，响应将通过 handleMessage 异步处理
            SocketMessage request = new SocketMessage(
                    MessageType.QUERY_TRAIN_LIST,
                    null,
                    "source-system",
                    "ticket-core"
            );
            socketAdapter.sendMessage(request);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public Train getRealTimeTrainData(String trainId) {
        return realTimeTrainCache.get(trainId);
    }

    @Override
    public SocketMessage handleMessage(SocketMessage request) {
        if (request == null) return null;

        // 处理心跳响应
        if (request.getType() == MessageType.HEARTBEAT) {
            this.connectedToCore = true;
            return request.createResponse("ACK");
        }

        // 处理实时车次列表响应 (更新缓存)
        if (request.getType() == MessageType.QUERY_TRAIN_LIST) {
            try {
                String json = JsonUtils.toJson(request.getData());
                List<Train> realTimeList = JsonUtils.safeFromJsonArray(json, Train.class);

                if (realTimeList != null) {
                    realTimeTrainCache.clear();
                    for (Train t : realTimeList) {
                        realTimeTrainCache.put(t.getTrainId(), t);
                    }
                }
            } catch (Exception e) {
                System.err.println("解析实时数据失败: " + e.getMessage());
            }
            return null;
        }

        return null;
    }

    // ==================== 库存管理核心修复 ====================

    @Override
    public boolean addTicketsToTrain(String trainId, String seatType, int count) {
        Train train = trains.get(trainId);
        if (train == null) return false;
        if (count <= 0) return false;

        synchronized (train) { // 加锁防止并发冲突
            Map<String, Integer> inventory = train.getSeatInventory();
            if (inventory == null) {
                inventory = new HashMap<>();
                train.setSeatInventory(inventory);
            }

            int current = inventory.getOrDefault(seatType, 0);

            // 数据限制检查
            if (current + count > MAX_SEAT_COUNT) {
                System.out.println("❌ 加票失败: 超过最大限制 " + MAX_SEAT_COUNT);
                return false;
            }

            inventory.put(seatType, current + count);
            updateTotalSeats(train);
        }

        System.out.println("✅ 加票成功: " + trainId + " [" + seatType + "] +" + count);

        // 异步同步到核心，避免阻塞UI
        new Thread(() -> syncTrainInfoToCore(train)).start();
        return true;
    }

    @Override
    public boolean reduceTicketsFromTrain(String trainId, String seatType, int count) {
        Train train = trains.get(trainId);
        if (train == null) return false;
        if (count <= 0) return false;

        synchronized (train) {
            Map<String, Integer> inventory = train.getSeatInventory();
            if (inventory == null) return false;

            int current = inventory.getOrDefault(seatType, 0);

            // 数据限制检查
            if (current - count < MIN_SEAT_COUNT) {
                System.out.println("❌ 减票失败: 余票不足或低于 " + MIN_SEAT_COUNT);
                return false;
            }

            inventory.put(seatType, current - count);
            updateTotalSeats(train);
        }

        System.out.println("✅ 减票成功: " + trainId + " [" + seatType + "] -" + count);

        new Thread(() -> syncTrainInfoToCore(train)).start();
        return true;
    }

    @Override
    public boolean setTicketsForTrain(String trainId, String seatType, int count) {
        Train train = trains.get(trainId);
        if (train == null) return false;

        // 数据限制检查
        if (count < MIN_SEAT_COUNT || count > MAX_SEAT_COUNT) {
            System.out.println("❌ 设置失败: 数量必须在 " + MIN_SEAT_COUNT + " - " + MAX_SEAT_COUNT + " 之间");
            return false;
        }

        synchronized (train) {
            Map<String, Integer> inventory = train.getSeatInventory();
            if (inventory == null) {
                inventory = new HashMap<>();
                train.setSeatInventory(inventory);
            }
            inventory.put(seatType, count);
            updateTotalSeats(train);
        }

        new Thread(() -> syncTrainInfoToCore(train)).start();
        return true;
    }

    private void updateTotalSeats(Train train) {
        if (train.getSeatInventory() != null) {
            int total = train.getSeatInventory().values().stream().mapToInt(i -> i).sum();
            train.setTotalSeats(total);
        }
    }

    // ==================== 数据加载与默认数据 ====================

    @Override
    public void loadInitialData() {
        try {
            // 简单实现：每次启动如果没数据则创建默认数据
            if (trains.isEmpty()) {
                createDefaultTrains();
            }
            // 启动后自动同步所有数据
            new Thread(() -> {
                try { Thread.sleep(3000); syncAllTrainsToCore(); } catch (Exception e) {}
            }).start();
        } catch (Exception e) {
            e.printStackTrace();
            createDefaultTrains();
        }
    }

    /**
     * 创建默认数据 (含商务座、跨天配置)
     */
    private void createDefaultTrains() {
        String today = java.time.LocalDate.now().toString();
        String tomorrow = java.time.LocalDate.now().plusDays(1).toString();

        // 1. 京沪高铁 (当日达)
        Train t1 = new Train("G1", "复兴号", "北京南", "上海虹桥", "09:00", "13:30", today, today, "高铁", 0);
        t1.setBasePrice(668.0);
        Map<String, Integer> inv1 = new HashMap<>();
        inv1.put("二等座", 50);
        inv1.put("一等座", 100);
        inv1.put("商务座", 30); // ✅ 默认包含商务座
        t1.setSeatInventory(inv1);
        updateTotalSeats(t1);

        // 2. 动卧 (跨天)
        Train t2 = new Train("D903", "动卧", "北京西", "深圳北", "20:05", "07:10", today, tomorrow, "动车", 0);
        t2.setBasePrice(880.0);
        Map<String, Integer> inv2 = new HashMap<>();
        inv2.put("二等座", 100);
        inv2.put("软卧", 100); // 注意：总和为200，符合限制
        t2.setSeatInventory(inv2);
        updateTotalSeats(t2);

        trains.put(t1.getTrainId(), t1);
        trains.put(t2.getTrainId(), t2);
        System.out.println("✅ 默认数据加载完成 (含商务座/跨天)");
    }

    // ==================== 基础操作 ====================

    @Override public List<Train> getAllTrains() { return new ArrayList<>(trains.values()); }
    @Override public Train getTrainById(String id) { return trains.get(id); }

    @Override
    public boolean addNewTrain(Train train) {
        if (train == null || train.getTrainId() == null) return false;

        // 新增车次时的总量限制检查
        if (train.getTotalAvailableTickets() > MAX_SEAT_COUNT) {
            System.out.println("❌ 新增失败: 总票数超过 " + MAX_SEAT_COUNT);
            return false;
        }

        trains.put(train.getTrainId(), train);
        syncTrainInfoToCore(train);
        return true;
    }

    @Override
    public boolean updateTrain(Train train) {
        return addNewTrain(train);
    }

    @Override
    public boolean deleteTrain(String trainId) {
        return trains.remove(trainId) != null;
    }

    // ==================== 通信同步 ====================

    @Override
    public boolean syncTrainInfoToCore(Train train) {
        if (socketAdapter == null) return false;
        try {
            SocketMessage msg = new SocketMessage(MessageType.SYNC_TRAIN_INFO, train, "source", "core");
            return socketAdapter.sendMessage(msg);
        } catch (Exception e) {
            System.out.println("同步失败: " + e.getMessage());
            return false;
        }
    }

    @Override
    public boolean syncAllTrainsToCore() {
        if (socketAdapter == null) return false;
        boolean allSuccess = true;
        for (Train t : trains.values()) {
            if (!syncTrainInfoToCore(t)) allSuccess = false;
            try { Thread.sleep(50); } catch (Exception e) {}
        }
        return allSuccess;
    }

    @Override public Map<String, Integer> getTrainInventory(String id) {
        Train t = trains.get(id); return t != null ? t.getSeatInventory() : new HashMap<>();
    }
    @Override public int getTotalTicketsCount() {
        return trains.values().stream().mapToInt(Train::getTotalSeats).sum();
    }
    @Override public boolean isConnectedToCore() {
        return socketAdapter != null && socketAdapter.isConnectedToCore();
    }
    @Override public int getSyncedTrainCount() { return 0; } // 简化
    @Override public String getSystemStatus() { return "Running"; }
    @Override public void saveCurrentData() {}
}