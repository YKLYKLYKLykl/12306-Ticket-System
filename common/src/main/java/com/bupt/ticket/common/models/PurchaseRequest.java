package com.bupt.ticket.common.models;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.constants.TestMode;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * 购票请求模型 - 扩展支持往返票
 */
public class PurchaseRequest implements Serializable {
    private static final long serialVersionUID = 1L;

    private String terminalId;           // 终端ID
    private String trainId;              // 车次号 (单程票) 或 去程车次 (往返票)
    private String travelDate;           // 乘车日期
    private String seatType;             // 席位类型
    private int passengerCount;          // 购票人数
    private List<String> passengerNames; // 乘客名单
    private String contactInfo;          // 联系方式

    // 【新增】座位偏好标签 (A/B/C/D/F)
    private String seatLabel;

    // 【新增】并发测试模式
    private TestMode testMode;

    // =============== 【新增】往返票支持 ===============
    private boolean roundTrip = false;           // 是否往返票
    private String returnTrainId;                // 返程车次ID
    private String returnSeatType;               // 返程座位类型（可选，默认同去程）
    private String returnTravelDate;             // 返程日期（可选，默认同去程）

    // 购票类型枚举
    public enum PurchaseType {
        SINGLE,      // 单程票
        ROUND_TRIP   // 往返票
    }
    private PurchaseType purchaseType = PurchaseType.SINGLE;

    public PurchaseRequest() {
        // 默认使用正常模式
        this.testMode = TestMode.NORMAL;
    }

    public PurchaseRequest(String terminalId, String trainId, String seatType, int passengerCount) {
        this();
        this.terminalId = terminalId;
        this.trainId = trainId;
        this.seatType = seatType;
        this.passengerCount = passengerCount;
    }

    // =============== Getter和Setter ===============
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

    // =============== 【新增】往返票 Getter/Setter ===============
    public boolean isRoundTrip() { return roundTrip; }
    public void setRoundTrip(boolean roundTrip) {
        this.roundTrip = roundTrip;
        this.purchaseType = roundTrip ? PurchaseType.ROUND_TRIP : PurchaseType.SINGLE;
    }

    public String getReturnTrainId() { return returnTrainId; }
    public void setReturnTrainId(String returnTrainId) { this.returnTrainId = returnTrainId; }

    public String getReturnSeatType() { return returnSeatType; }
    public void setReturnSeatType(String returnSeatType) { this.returnSeatType = returnSeatType; }

    public String getReturnTravelDate() { return returnTravelDate; }
    public void setReturnTravelDate(String returnTravelDate) { this.returnTravelDate = returnTravelDate; }

    public PurchaseType getPurchaseType() { return purchaseType; }
    public void setPurchaseType(PurchaseType purchaseType) {
        this.purchaseType = purchaseType;
        this.roundTrip = (purchaseType == PurchaseType.ROUND_TRIP);
    }

    // =============== 验证逻辑 ===============
    public boolean isValid() {
        // 基本验证
        boolean basicValid = terminalId != null && !terminalId.trim().isEmpty() &&
                trainId != null && !trainId.trim().isEmpty() &&
                travelDate != null && !travelDate.trim().isEmpty() &&
                isValidTravelDate() &&
                seatType != null && !seatType.trim().isEmpty() &&
                passengerCount >= AppConfig.Business.MIN_PASSENGERS &&
                passengerCount <= AppConfig.Business.MAX_PASSENGERS;

        if (!basicValid) return false;

        // 往返票额外验证
        if (roundTrip) {
            return returnTrainId != null && !returnTrainId.trim().isEmpty();
        }

        return true;
    }

    public String getValidationError() {
        if (terminalId == null || terminalId.trim().isEmpty()) return "终端ID不能为空";
        if (trainId == null || trainId.trim().isEmpty()) return "车次号不能为空";
        if (travelDate == null || travelDate.trim().isEmpty()) return "乘车日期不能为空";
        if (!isValidTravelDate()) return "乘车日期格式错误或已过期";
        if (seatType == null || seatType.trim().isEmpty()) return "席位类型不能为空";
        if (passengerCount < AppConfig.Business.MIN_PASSENGERS) return "购票人数不能少于" + AppConfig.Business.MIN_PASSENGERS + "人";
        if (passengerCount > AppConfig.Business.MAX_PASSENGERS) return "购票人数不能超过" + AppConfig.Business.MAX_PASSENGERS + "人";

        // 往返票验证
        if (roundTrip && (returnTrainId == null || returnTrainId.trim().isEmpty())) {
            return "往返票必须指定返程车次";
        }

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

    // =============== 【新增】辅助方法 ===============

    /**
     * 获取返程座位类型（如果未指定则使用去程座位类型）
     */
    public String getEffectiveReturnSeatType() {
        return returnSeatType != null ? returnSeatType : seatType;
    }

    /**
     * 获取返程日期（如果未指定则使用去程日期）
     */
    public String getEffectiveReturnTravelDate() {
        return returnTravelDate != null ? returnTravelDate : travelDate;
    }

    @Override
    public String toString() {
        String base = String.format("PurchaseRequest{terminal='%s', mode=%s, passengers=%d, testMode=%s",
                terminalId, purchaseType, passengerCount, testMode);

        if (roundTrip) {
            return base + String.format(", roundTrip=true, trains=[%s -> %s], seats=[%s -> %s]}",
                    trainId, returnTrainId, seatType, getEffectiveReturnSeatType());
        } else {
            return base + String.format(", train='%s', seatType='%s']}", trainId, seatType);
        }
    }
}