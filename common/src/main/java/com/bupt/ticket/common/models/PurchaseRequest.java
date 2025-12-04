package com.bupt.ticket.common.models;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.constants.TestMode;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/**
 * 购票请求模型 - 包含选座信息
 */
public class PurchaseRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String terminalId;           // 终端ID
    private String trainId;              // 车次号
    private String travelDate;           // 乘车日期
    private String seatType;             // 席位类型
    private int passengerCount;          // 购票人数
    private List<String> passengerNames; // 乘客名单
    private String contactInfo;          // 联系方式

    // 【新增】座位偏好标签 (A/B/C/D/F)
    private String seatLabel;

    // 【新增】并发测试模式
    private TestMode testMode;

    public PurchaseRequest() {}

    public PurchaseRequest(String terminalId, String trainId, String seatType, int passengerCount) {
        this.terminalId = terminalId;
        this.trainId = trainId;
        this.seatType = seatType;
        this.passengerCount = passengerCount;
        // 默认使用正常模式
        this.testMode = TestMode.NORMAL;
    }

    // Getter和Setter
    public String getSeatLabel() { return seatLabel; }
    public void setSeatLabel(String seatLabel) { this.seatLabel = seatLabel; }

    public TestMode getTestMode() { return testMode; }
    public void setTestMode(TestMode testMode) { this.testMode = testMode; }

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

    public boolean isValid() {
        return terminalId != null && !terminalId.trim().isEmpty() &&
                trainId != null && !trainId.trim().isEmpty() &&
                travelDate != null && !travelDate.trim().isEmpty() &&
                isValidTravelDate() &&
                seatType != null && !seatType.trim().isEmpty() &&
                passengerCount >= AppConfig.Business.MIN_PASSENGERS &&
                passengerCount <= AppConfig.Business.MAX_PASSENGERS;
    }

    public String getValidationError() {
        if (terminalId == null || terminalId.trim().isEmpty()) return "终端ID不能为空";
        if (trainId == null || trainId.trim().isEmpty()) return "车次号不能为空";
        if (travelDate == null || travelDate.trim().isEmpty()) return "乘车日期不能为空";
        if (!isValidTravelDate()) return "乘车日期格式错误或已过期";
        if (seatType == null || seatType.trim().isEmpty()) return "席位类型不能为空";
        if (passengerCount < AppConfig.Business.MIN_PASSENGERS) return "购票人数不能少于" + AppConfig.Business.MIN_PASSENGERS + "人";
        if (passengerCount > AppConfig.Business.MAX_PASSENGERS) return "购票人数不能超过" + AppConfig.Business.MAX_PASSENGERS + "人";
        return null;
    }

    public boolean isValidTravelDate() {
        if (travelDate == null || travelDate.trim().isEmpty()) return false;
        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            LocalDate date = LocalDate.parse(travelDate.trim(), formatter);
            LocalDate today = LocalDate.now();
            return !date.isBefore(today);
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    public String getFormattedTravelDate() {
        if (isValidTravelDate()) {
            try {
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
                LocalDate date = LocalDate.parse(travelDate.trim(), formatter);
                return date.format(DateTimeFormatter.ofPattern("yyyy年MM月dd日"));
            } catch (Exception e) {
                return travelDate;
            }
        }
        return travelDate;
    }

    @Override
    public String toString() {
        return String.format("PurchaseRequest{terminal='%s', train='%s', seatType='%s', seatLabel='%s', testMode=%s, passengers=%d}",
                terminalId, trainId, seatType, seatLabel, testMode, passengerCount);
    }
}