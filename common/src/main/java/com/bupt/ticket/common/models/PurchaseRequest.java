package com.bupt.ticket.common.models;

import com.bupt.ticket.common.config.AppConfig;

import java.io.Serializable;
import java.util.List;

// 在 PurchaseRequest.java 中添加以下方法

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;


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

    // 在验证方法中添加日期验证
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
        if (terminalId == null || terminalId.trim().isEmpty()) {
            return "终端ID不能为空";
        }
        if (trainId == null || trainId.trim().isEmpty()) {
            return "车次号不能为空";
        }
        if (travelDate == null || travelDate.trim().isEmpty()) {
            return "乘车日期不能为空";
        }
        if (!isValidTravelDate()) {
            return "乘车日期格式错误或已过期，请使用YYYY-MM-DD格式";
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


    /**
     * 验证乘车日期是否有效
     */
    public boolean isValidTravelDate() {
        if (travelDate == null || travelDate.trim().isEmpty()) {
            return false;
        }

        try {
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
            LocalDate date = LocalDate.parse(travelDate.trim(), formatter);
            LocalDate today = LocalDate.now();

            // 🔧 修复：放宽日期验证，允许今天及以后的日期
            boolean isValid = !date.isBefore(today);

            if (!isValid) {
                System.out.println("❌ 乘车日期已过期: " + travelDate + " (今天: " + today + ")");
            } else {
                System.out.println("✅ 乘车日期有效: " + travelDate);
            }

            return isValid;
        } catch (DateTimeParseException e) {
            System.out.println("❌ 乘车日期格式错误: " + travelDate + " 错误: " + e.getMessage());
            return false;
        }
    }

    /**
     * 获取格式化的乘车日期
     */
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
        return String.format("PurchaseRequest{terminal='%s', train='%s', seatType='%s', passengers=%d}",
                terminalId, trainId, seatType, passengerCount);
    }
}