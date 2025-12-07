package com.bupt.ticket.source.service;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;

import java.util.List;
import java.util.Map;

public interface SourceService {
    // 数据管理
    void loadInitialData();
    void saveCurrentData();

    // 车次管理
    List<Train> getAllTrains();
    Train getTrainById(String trainId);
    boolean addNewTrain(Train train);
    boolean updateTrain(Train train);
    boolean deleteTrain(String trainId);

    // 票务管理
    boolean addTicketsToTrain(String trainId, String seatType, int count);
    boolean reduceTicketsFromTrain(String trainId, String seatType, int count);
    boolean setTicketsForTrain(String trainId, String seatType, int count);

    // 库存查询
    Map<String, Integer> getTrainInventory(String trainId);
    int getTotalTicketsCount();

    // 通信管理
    SocketMessage handleMessage(SocketMessage request);
    boolean syncTrainInfoToCore(Train train);
    boolean syncAllTrainsToCore();

    // 状态监控
    boolean isConnectedToCore();
    int getSyncedTrainCount();
    String getSystemStatus();

    // 【新增】实时数据支持
    void fetchRealTimeDataFromCore(); // 向Core拉取最新数据
    Train getRealTimeTrainData(String trainId); // 获取本地缓存的Core数据

}