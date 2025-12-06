package com.bupt.ticket.common.models;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 车次信息模型 - 升级版 (支持跨天、商务座)
 */
public class Train implements Serializable {
    private static final long serialVersionUID = 1L;

    private String trainId;
    private String trainName;
    private String fromStation;
    private String toStation;
    private String departureTime; // e.g. "23:00"
    private String arrivalTime;   // e.g. "02:00"

    private String travelDate;    // 发车日期 e.g. "2024-01-01"
    // 【新增】到达日期，用于处理跨天 e.g. "2024-01-02"
    private String arrivalDate;

    private Map<String, Integer> seatInventory;
    private double basePrice;
    private String trainType;
    private int totalSeats;
    private boolean availableForChange;

    private int carriageCount = 8;
    private int rowCount = 20;

    public Train() {
        this.seatInventory = new HashMap<>();
        this.availableForChange = true;
    }

    // 全参数构造函数更新
    public Train(String trainId, String trainName, String fromStation, String toStation,
                 String departureTime, String arrivalTime,
                 String travelDate, String arrivalDate, // 新增参数
                 String trainType, int totalSeats) {
        this();
        this.trainId = trainId;
        this.trainName = trainName;
        this.fromStation = fromStation;
        this.toStation = toStation;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.travelDate = travelDate;
        this.arrivalDate = arrivalDate; // 赋值
        this.trainType = trainType;
        this.totalSeats = totalSeats;
    }

    // Getter Setter for arrivalDate
    public String getArrivalDate() { return arrivalDate; }
    public void setArrivalDate(String arrivalDate) { this.arrivalDate = arrivalDate; }

    // --- 原有 Getter Setter 保持不变 ---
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
    public void setSeatInventory(Map<String, Integer> seatInventory) { this.seatInventory = seatInventory; }
    public double getBasePrice() { return basePrice; }
    public void setBasePrice(double basePrice) { this.basePrice = basePrice; }
    public String getTravelDate() { return travelDate; }
    public void setTravelDate(String travelDate) { this.travelDate = travelDate; }
    public String getTrainType() { return trainType; }
    public void setTrainType(String trainType) { this.trainType = trainType; }
    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }
    public boolean isAvailableForChange() { return availableForChange; }
    public void setAvailableForChange(boolean availableForChange) { this.availableForChange = availableForChange; }
    public int getCarriageCount() { return carriageCount; }
    public void setCarriageCount(int carriageCount) { this.carriageCount = carriageCount; }
    public int getRowCount() { return rowCount; }
    public void setRowCount(int rowCount) { this.rowCount = rowCount; }

    // 业务方法
    public int getTotalAvailableTickets() {
        if (seatInventory == null) return 0;
        return seatInventory.values().stream().mapToInt(Integer::intValue).sum();
    }

    /**
     * 获取带日期说明的到达时间字符串
     * e.g. "02:00 (次日)"
     */
    public String getFormattedArrivalTime() {
        if (arrivalDate != null && travelDate != null && !arrivalDate.equals(travelDate)) {
            return arrivalTime + " (次日)"; // 简单显示，实际可比较日期差
        }
        return arrivalTime;
    }

    @Override
    public String toString() {
        return String.format("%s %s-%s", trainId, fromStation, toStation);
    }
}