package com.bupt.ticket.common.utils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

/**
 * 时间处理工具类
 */
public class TimeUtils {
    private static final DateTimeFormatter DEFAULT_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private TimeUtils() {
        // 工具类，防止实例化
    }

    /**
     * 获取当前时间字符串
     */
    public static String getCurrentTimeString() {
        return LocalDateTime.now().format(DEFAULT_FORMATTER);
    }

    /**
     * 格式化时间
     */
    public static String formatTime(LocalDateTime dateTime) {
        return dateTime != null ? dateTime.format(DEFAULT_FORMATTER) : "null";
    }

    /**
     * 解析时间字符串
     */
    public static LocalDateTime parseTime(String timeString) {
        return LocalDateTime.parse(timeString, DEFAULT_FORMATTER);
    }

    /**
     * 计算两个时间的差值（秒）
     */
    public static long getSecondsBetween(LocalDateTime start, LocalDateTime end) {
        return java.time.Duration.between(start, end).getSeconds();
    }

    /**
     * 获取未来的时间
     */
    public static LocalDateTime getFutureTime(int seconds) {
        return LocalDateTime.now().plusSeconds(seconds);
    }

    /**
     * 安全休眠
     */
    public static void safeSleep(long milliseconds) {
        try {
            TimeUnit.MILLISECONDS.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException("线程休眠被中断", e);
        }
    }

    /**
     * 检查是否超时
     */
    public static boolean isTimeout(LocalDateTime startTime, int timeoutSeconds) {
        return LocalDateTime.now().isAfter(startTime.plusSeconds(timeoutSeconds));
    }
}