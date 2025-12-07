package com.bupt.ticket.source.api;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.source.service.SourceService;

import java.util.*;

public class MockSourceService implements SourceService {
    private Map<String, Train> mockTrains;
    private boolean connected;

    public MockSourceService() {
        this.mockTrains = new HashMap<>();
        this.connected = true;
        initializeMockData();
    }

    private void initializeMockData() {
        // 添加一些模拟车次数据
        Train train1 = new Train();
        train1.setTrainId("G101");
        train1.setTrainName("京沪高铁");
        train1.setFromStation("北京南");
        train1.setToStation("上海虹桥");
        train1.setDepartureTime("08:00");
        train1.setArrivalTime("13:00");
        train1.setBasePrice(553.0);

        Map<String, Integer> inventory1 = new HashMap<>();
        inventory1.put("二等座", 200);
        inventory1.put("一等座", 100);
        inventory1.put("商务座", 30);
        train1.setSeatInventory(inventory1);

        mockTrains.put("G101", train1);

        Train train2 = new Train();
        train2.setTrainId("G102");
        train2.setTrainName("京沪高铁");
        train2.setFromStation("北京南");
        train2.setToStation("上海虹桥");
        train2.setDepartureTime("10:00");
        train2.setArrivalTime("15:00");
        train2.setBasePrice(553.0);

        Map<String, Integer> inventory2 = new HashMap<>();
        inventory2.put("二等座", 180);
        inventory2.put("一等座", 80);
        inventory2.put("商务座", 20);
        train2.setSeatInventory(inventory2);

        mockTrains.put("G102", train2);
    }

    @Override
    public void loadInitialData() {
        System.out.println("Mock: 加载初始数据");
    }

    @Override
    public void saveCurrentData() {
        System.out.println("Mock: 保存当前数据");
    }

    @Override
    public List<Train> getAllTrains() {
        return new ArrayList<>(mockTrains.values());
    }

    @Override
    public Train getTrainById(String trainId) {
        return mockTrains.get(trainId);
    }

    @Override
    public boolean addNewTrain(Train train) {
        if (train == null || train.getTrainId() == null) {
            return false;
        }
        mockTrains.put(train.getTrainId(), train);
        return true;
    }

    @Override
    public boolean updateTrain(Train train) {
        return addNewTrain(train); // Mock中更新和新增逻辑相同
    }

    @Override
    public boolean deleteTrain(String trainId) {
        return mockTrains.remove(trainId) != null;
    }

    @Override
    public boolean addTicketsToTrain(String trainId, String seatType, int count) {
        Train train = mockTrains.get(trainId);
        if (train == null) return false;

        Map<String, Integer> inventory = train.getSeatInventory();
        int current = inventory.getOrDefault(seatType, 0);
        inventory.put(seatType, current + count);
        return true;
    }

    @Override
    public boolean reduceTicketsFromTrain(String trainId, String seatType, int count) {
        Train train = mockTrains.get(trainId);
        if (train == null) return false;

        Map<String, Integer> inventory = train.getSeatInventory();
        int current = inventory.getOrDefault(seatType, 0);
        if (current < count) return false;

        inventory.put(seatType, current - count);
        return true;
    }

    @Override
    public boolean setTicketsForTrain(String trainId, String seatType, int count) {
        Train train = mockTrains.get(trainId);
        if (train == null) return false;

        train.getSeatInventory().put(seatType, count);
        return true;
    }

    @Override
    public Map<String, Integer> getTrainInventory(String trainId) {
        Train train = mockTrains.get(trainId);
        return train != null ? train.getSeatInventory() : Collections.emptyMap();
    }

    @Override
    public int getTotalTicketsCount() {
        return mockTrains.values().stream()
                .mapToInt(train -> train.getSeatInventory().values().stream().mapToInt(Integer::intValue).sum())
                .sum();
    }

    @Override
    public SocketMessage handleMessage(SocketMessage request) {
        // Mock响应
        return request.createResponse("MOCK_RESPONSE");
    }

    @Override
    public boolean syncTrainInfoToCore(Train train) {
        System.out.println("Mock: 同步车次信息到核心系统: " + train.getTrainId());
        return true;
    }

    @Override
    public boolean syncAllTrainsToCore() {
        System.out.println("Mock: 同步所有车次到核心系统");
        return true;
    }

    @Override
    public boolean isConnectedToCore() {
        return connected;
    }

    @Override
    public int getSyncedTrainCount() {
        return mockTrains.size();
    }

    @Override
    public String getSystemStatus() {
        return String.format("Mock状态 - 车次数量: %d, 连接状态: %s",
                mockTrains.size(), connected ? "已连接" : "未连接");
    }

    // ==================== 新增接口实现 ====================

    @Override
    public void fetchRealTimeDataFromCore() {
        System.out.println("Mock: 模拟获取实时数据 (不执行网络请求)");
    }

    @Override
    public Train getRealTimeTrainData(String trainId) {
        // 在Mock模式下，直接返回本地数据作为实时数据
        return mockTrains.get(trainId);
    }
}