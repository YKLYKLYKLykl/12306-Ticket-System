package com.bupt.ticket.source.config;

public class SourceConfig {
    // 修正数据文件路径 - 使用相对路径
    public static final String INITIAL_DATA_FILE = "src/main/resources/data/trains.json";
    public static final int SOURCE_SYSTEM_ID = 1000;
    public static final String SOURCE_SYSTEM_NAME = "票源管理系统";

    // 数据同步配置
    public static final long SYNC_INTERVAL_MS = 10000; // 10秒同步一次
    public static final int MAX_RETRY_COUNT = 3;

    // UI配置
    public static final int UI_UPDATE_INTERVAL_MS = 3000; // 3秒更新一次UI

    // 连接配置
    public static final int CONNECTION_RETRY_DELAY_MS = 5000; // 5秒重试间隔
    public static final int MAX_SYNC_RETRY_COUNT = 3; // 最大同步重试次数

    // 网络配置
    public static final int SOCKET_TIMEOUT_MS = 5000;
    public static final int HEARTBEAT_INTERVAL_MS = 30000;
}