package com.bupt.ticket.common.models;

import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;

/**
 * 车次信息模型 - 对应PDF中的车次信息要求，扩展改签功能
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
    private String travelDate;           // 乘车日期
    private String trainType;            // 列车类型（高铁、动车等）
    private int totalSeats;              // 总座位数
    private boolean availableForChange;  // 是否可用于改签

    public Train() {
        this.seatInventory = new HashMap<>();
        this.availableForChange = true; // 默认可用于改签
    }

    public Train(String trainId, String fromStation, String toStation) {
        this();
        this.trainId = trainId;
        this.fromStation = fromStation;
        this.toStation = toStation;
    }

    // ==================== 新增完整构造方法 ====================
    public Train(String trainId, String trainName, String fromStation, String toStation,
                 String departureTime, String arrivalTime, String travelDate,
                 String trainType, int totalSeats) {
        this(trainId, fromStation, toStation);
        this.trainName = trainName;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.travelDate = travelDate;
        this.trainType = trainType;
        this.totalSeats = totalSeats;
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

    public String getTravelDate() { return travelDate; }
    public void setTravelDate(String travelDate) { this.travelDate = travelDate; }

    // ==================== 新增getter/setter ====================
    public String getTrainType() { return trainType; }
    public void setTrainType(String trainType) { this.trainType = trainType; }

    public int getTotalSeats() { return totalSeats; }
    public void setTotalSeats(int totalSeats) { this.totalSeats = totalSeats; }

    public boolean isAvailableForChange() { return availableForChange; }
    public void setAvailableForChange(boolean availableForChange) {
        this.availableForChange = availableForChange;
    }

    // 业务方法
    public int getTotalAvailableTickets() {
        return seatInventory.values().stream().mapToInt(Integer::intValue).sum();
    }

    public boolean hasAvailableSeats(String seatType, int count) {
        Integer available = seatInventory.get(seatType);
        return available != null && available >= count;
    }

    // ==================== 新增改签相关方法 ====================

    /**
     * 获取指定座位类型的余票数量
     */
    public int getAvailableSeatsByType(String seatType) {
        Integer available = seatInventory.get(seatType);
        return available != null ? available : 0;
    }

    /**
     * 检查车次是否可用于改签
     */
    public boolean isSuitableForChange(String originalTrainId) {
        // 不能改签到同一车次
        if (trainId.equals(originalTrainId)) {
            return false;
        }

        // 检查是否可用于改签
        if (!availableForChange) {
            return false;
        }

        // 检查是否有余票
        return getTotalAvailableTickets() > 0;
    }

    /**
     * 获取车次详细信息
     */
    public String getTrainDetails() {
        return String.format("%s %s %s→%s %s-%s 余票:%d",
                trainId, trainName, fromStation, toStation,
                departureTime, arrivalTime, getTotalAvailableTickets());
    }

    /**
     * 获取格式化发车日期时间
     */
    public String getFormattedDeparture() {
        return travelDate + " " + departureTime;
    }

    /**
     * 获取车次状态描述
     */
    public String getStatusDescription() {
        if (getTotalAvailableTickets() == 0) {
            return "已售罄";
        } else if (getTotalAvailableTickets() < 10) {
            return "余票紧张";
        } else {
            return "有票";
        }
    }

    /**
     * 检查车次是否已发车
     */
    public boolean isDeparted() {
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm");
            java.util.Date departure = sdf.parse(travelDate + " " + departureTime);
            return departure.before(new java.util.Date());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 获取距离发车的剩余时间（分钟）
     */
    public long getRemainingMinutes() {
        try {
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm");
            java.util.Date departure = sdf.parse(travelDate + " " + departureTime);
            long diff = departure.getTime() - System.currentTimeMillis();
            return diff > 0 ? diff / (60 * 1000) : -1;
        } catch (Exception e) {
            return -1;
        }
    }

    /**
     * 检查是否在改签时间范围内（发车前2小时）
     */
    public boolean isWithinChangeTimeLimit() {
        long remainingMinutes = getRemainingMinutes();
        return remainingMinutes > 0 && remainingMinutes > 120; // 2小时=120分钟
    }

    /**
     * 更新座位库存
     */
    public void updateSeatInventory(String seatType, int count) {
        seatInventory.put(seatType, count);
    }

    /**
     * 获取所有可用的座位类型
     */
    public java.util.List<String> getAvailableSeatTypes() {
        java.util.List<String> availableTypes = new java.util.ArrayList<>();
        for (Map.Entry<String, Integer> entry : seatInventory.entrySet()) {
            if (entry.getValue() > 0) {
                availableTypes.add(entry.getKey());
            }
        }
        return availableTypes;
    }

    @Override
    public String toString() {
        return String.format("Train{id='%s', name='%s', from='%s', to='%s', date='%s', time='%s-%s', seats=%s, availableForChange=%s}",
                trainId, trainName, fromStation, toStation, travelDate,
                departureTime, arrivalTime, seatInventory, availableForChange);
    }

    /**
     * 获取简化的车次信息
     */
    public String toSimpleString() {
        return String.format("%s %s→%s %s %s",
                trainId, fromStation, toStation, departureTime, getStatusDescription());
    }
}