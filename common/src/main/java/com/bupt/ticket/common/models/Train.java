package com.bupt.ticket.common.models;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * 车次信息模型 - 对应PDF中的车次信息要求
 */
public class Train implements Serializable {
    private static final long serialVersionUID = 1L;

    private String trainId;              // 车次号
    private String trainName;            // 车次名称
    private String fromStation;          // 始发站
    private String toStation;            // 终到站
    private String departureTime;        // 发车时间
    private String arrivalTime;          // 到达时间
    private Map<String, Integer> seatInventory; // 席位类型 -> 余票数量
    private double basePrice;            // 基准票价

    public Train() {
        this.seatInventory = new HashMap<>();
    }

    public Train(String trainId, String fromStation, String toStation) {
        this();
        this.trainId = trainId;
        this.fromStation = fromStation;
        this.toStation = toStation;
    }

    // Getter和Setter方法
    public String getTrainId() { return trainId; }
    public void setTrainId(String trainId) { this.trainId = trainId; }

    public String getTrainName() { return trainName; }
    public void setTrainName(String trainName) { this.trainName = trainName; }

    public String getFromStation() { return fromStation; }
    public void setFromStation(String fromStation) { this.fromStation = fromStation; }

    public String getToStation() { return toStation; }
    public void setToStation(String toStation) { this.toStation = toStation; }

    public String getDepartureTime() { return departureTime; }
    public void setDepartureTime(String departureTime) { this.departureTime = departureTime; }

    public String getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(String arrivalTime) { this.arrivalTime = arrivalTime; }

    public Map<String, Integer> getSeatInventory() { return seatInventory; }
    public void setSeatInventory(Map<String, Integer> seatInventory) {
        this.seatInventory = seatInventory;
    }

    public double getBasePrice() { return basePrice; }
    public void setBasePrice(double basePrice) { this.basePrice = basePrice; }

    // 业务方法
    public int getTotalAvailableTickets() {
        return seatInventory.values().stream().mapToInt(Integer::intValue).sum();
    }

    public boolean hasAvailableSeats(String seatType, int count) {
        Integer available = seatInventory.get(seatType);
        return available != null && available >= count;
    }

    @Override
    public String toString() {
        return String.format("Train{id='%s', from='%s', to='%s', seats=%s}",
                trainId, fromStation, toStation, seatInventory);
    }
}