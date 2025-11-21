package com.bupt.ticket.common.models;

import com.bupt.ticket.common.config.AppConfig;

import java.io.Serializable;
import java.util.List;

/**
 * 购票请求模型 - 对应PDF中的购票参数要求
 */
public class PurchaseRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String terminalId;           // 终端ID
    private String trainId;              // 车次号
    private String travelDate;           // 乘车日期
    private String seatType;             // 席位类型
    private int passengerCount;          // 购票人数(1-5)
    private List<String> passengerNames; // 乘客名单
    private String contactInfo;          // 联系方式

    public PurchaseRequest() {}

    public PurchaseRequest(String terminalId, String trainId, String seatType, int passengerCount) {
        this.terminalId = terminalId;
        this.trainId = trainId;
        this.seatType = seatType;
        this.passengerCount = passengerCount;
    }

    // Getter和Setter方法
    public String getTerminalId() { return terminalId; }
    public void setTerminalId(String terminalId) { this.terminalId = terminalId; }

    public String getTrainId() { return trainId; }
    public void setTrainId(String trainId) { this.trainId = trainId; }

    public String getTravelDate() { return travelDate; }
    public void setTravelDate(String travelDate) { this.travelDate = travelDate; }

    public String getSeatType() { return seatType; }
    public void setSeatType(String seatType) { this.seatType = seatType; }

    public int getPassengerCount() { return passengerCount; }
    public void setPassengerCount(int passengerCount) {
        this.passengerCount = passengerCount;
    }

    public List<String> getPassengerNames() { return passengerNames; }
    public void setPassengerNames(List<String> passengerNames) {
        this.passengerNames = passengerNames;
    }

    public String getContactInfo() { return contactInfo; }
    public void setContactInfo(String contactInfo) { this.contactInfo = contactInfo; }

    // 验证方法
    public boolean isValid() {
        return terminalId != null && !terminalId.trim().isEmpty() &&
                trainId != null && !trainId.trim().isEmpty() &&
                seatType != null && !seatType.trim().isEmpty() &&
                passengerCount >= AppConfig.Business.MIN_PASSENGERS &&
                passengerCount <= AppConfig.Business.MAX_PASSENGERS;
    }

    public String getValidationError() {
        if (terminalId == null || terminalId.trim().isEmpty()) {
            return "终端ID不能为空";
        }
        if (trainId == null || trainId.trim().isEmpty()) {
            return "车次号不能为空";
        }
        if (seatType == null || seatType.trim().isEmpty()) {
            return "席位类型不能为空";
        }
        if (passengerCount < AppConfig.Business.MIN_PASSENGERS) {
            return "购票人数不能少于" + AppConfig.Business.MIN_PASSENGERS + "人";
        }
        if (passengerCount > AppConfig.Business.MAX_PASSENGERS) {
            return "购票人数不能超过" + AppConfig.Business.MAX_PASSENGERS + "人";
        }
        return null;
    }

    @Override
    public String toString() {
        return String.format("PurchaseRequest{terminal='%s', train='%s', seatType='%s', passengers=%d}",
                terminalId, trainId, seatType, passengerCount);
    }
}