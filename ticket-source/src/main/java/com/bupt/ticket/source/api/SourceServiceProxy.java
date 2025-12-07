package com.bupt.ticket.source.api;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.source.service.SourceService;

import java.util.List;
import java.util.Map;

public class SourceServiceProxy implements SourceService {
    private final SourceService realService;

    public SourceServiceProxy(SourceService realService) {
        this.realService = realService;
    }

    @Override
    public void loadInitialData() {
        System.out.println("Proxy: 加载初始数据");
        realService.loadInitialData();
    }

    @Override
    public void saveCurrentData() {
        System.out.println("Proxy: 保存当前数据");
        realService.saveCurrentData();
    }

    @Override
    public List<Train> getAllTrains() {
        System.out.println("Proxy: 获取所有车次");
        return realService.getAllTrains();
    }

    @Override
    public Train getTrainById(String trainId) {
        System.out.println("Proxy: 根据ID获取车次: " + trainId);
        return realService.getTrainById(trainId);
    }

    @Override
    public boolean addNewTrain(Train train) {
        System.out.println("Proxy: 新增车次: " + (train != null ? train.getTrainId() : "null"));
        return realService.addNewTrain(train);
    }

    @Override
    public boolean updateTrain(Train train) {
        System.out.println("Proxy: 更新车次: " + (train != null ? train.getTrainId() : "null"));
        return realService.updateTrain(train);
    }

    @Override
    public boolean deleteTrain(String trainId) {
        System.out.println("Proxy: 删除车次: " + trainId);
        return realService.deleteTrain(trainId);
    }

    @Override
    public boolean addTicketsToTrain(String trainId, String seatType, int count) {
        System.out.println("Proxy: 向车次 " + trainId + " 的 " + seatType + " 增加 " + count + " 张票");
        return realService.addTicketsToTrain(trainId, seatType, count);
    }

    @Override
    public boolean reduceTicketsFromTrain(String trainId, String seatType, int count) {
        System.out.println("Proxy: 从车次 " + trainId + " 的 " + seatType + " 减少 " + count + " 张票");
        return realService.reduceTicketsFromTrain(trainId, seatType, count);
    }

    @Override
    public boolean setTicketsForTrain(String trainId, String seatType, int count) {
        System.out.println("Proxy: 设置车次 " + trainId + " 的 " + seatType + " 票数为 " + count);
        return realService.setTicketsForTrain(trainId, seatType, count);
    }

    @Override
    public Map<String, Integer> getTrainInventory(String trainId) {
        System.out.println("Proxy: 获取车次库存: " + trainId);
        return realService.getTrainInventory(trainId);
    }

    @Override
    public int getTotalTicketsCount() {
        System.out.println("Proxy: 获取总票数");
        return realService.getTotalTicketsCount();
    }

    @Override
    public SocketMessage handleMessage(SocketMessage request) {
        System.out.println("Proxy: 处理消息: " + request.getType());
        return realService.handleMessage(request);
    }

    @Override
    public boolean syncTrainInfoToCore(Train train) {
        System.out.println("Proxy: 同步车次信息到核心系统: " + (train != null ? train.getTrainId() : "null"));
        return realService.syncTrainInfoToCore(train);
    }

    @Override
    public boolean syncAllTrainsToCore() {
        System.out.println("Proxy: 同步所有车次到核心系统");
        return realService.syncAllTrainsToCore();
    }

    @Override
    public boolean isConnectedToCore() {
        return realService.isConnectedToCore();
    }

    @Override
    public int getSyncedTrainCount() {
        return realService.getSyncedTrainCount();
    }

    @Override
    public String getSystemStatus() {
        return realService.getSystemStatus();
    }

    // ==================== 以下为修复编译错误新增的方法 ====================

    @Override
    public void fetchRealTimeDataFromCore() {
        System.out.println("Proxy: 向核心系统请求实时数据");
        realService.fetchRealTimeDataFromCore();
    }

    @Override
    public Train getRealTimeTrainData(String trainId) {
        // 频繁调用可不打印日志，避免刷屏，或者保留以保持风格一致
        // System.out.println("Proxy: 获取实时数据缓存: " + trainId);
        return realService.getRealTimeTrainData(trainId);
    }
}