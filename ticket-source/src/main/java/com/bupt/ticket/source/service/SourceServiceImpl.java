package com.bupt.ticket.source.service;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.common.models.SocketMessage;
import com.bupt.ticket.common.constants.MessageType;
import com.bupt.ticket.common.constants.ErrorCode;
import com.bupt.ticket.common.utils.JsonUtils;
import com.bupt.ticket.source.config.SourceConfig;
import com.bupt.ticket.source.socket.SourceServiceSocketAdapter;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SourceServiceImpl implements SourceService {
    private Map<String, Train> trains;
    private boolean connectedToCore;
    private int syncedTrainCount;
    private SourceServiceSocketAdapter socketAdapter;

    public SourceServiceImpl(SourceServiceSocketAdapter socketAdapter) {
        this.trains = new ConcurrentHashMap<>();
        this.connectedToCore = false;
        this.syncedTrainCount = 0;
        this.socketAdapter = socketAdapter; // 保存适配器引用
    }

    @Override
    public void loadInitialData() {
        try {
            // 确保数据目录存在
            Files.createDirectories(Paths.get(SourceConfig.INITIAL_DATA_FILE).getParent());

//            // 🔧 新增：打印文件路径信息
            java.nio.file.Path filePath = Paths.get(SourceConfig.INITIAL_DATA_FILE);
//            System.out.println("📁 尝试读取文件: " + filePath.toAbsolutePath());
//            System.out.println("📁 文件是否存在: " + Files.exists(filePath));

            if (Files.exists(filePath)) {
                String data = new String(Files.readAllBytes(filePath));
                System.out.println("读取到数据文件内容长度: " + data.length());
                System.out.println("data.trim().isEmpty(): " + data.trim().isEmpty());

                if (!data.trim().isEmpty()) {
                    // 🔧 使用项目自有的JsonUtils.safeFromJsonArray方法
                    List<Train> trainList = JsonUtils.safeFromJsonArray(data, Train.class);

                    System.out.println(trainList);

                    if (trainList != null && !trainList.isEmpty()) {
                        for (Train train : trainList) {
                            if (train != null && train.getTrainId() != null) {
                                // 确保库存不为null
                                if (train.getSeatInventory() == null) {
                                    train.setSeatInventory(new HashMap<>());
                                }
                                trains.put(train.getTrainId(), train);
                                System.out.println("加载车次: " + train.getTrainId() + " - " + train.getTrainName());
                            }
                        }
                        System.out.println("加载初始数据完成，共 " + trains.size() + " 个车次");
                    } else {
                        // 如果解析失败，创建默认数据
                        System.out.println("数据文件解析为空，创建默认数据");
                        createDefaultTrains();
                    }
                } else {
                    System.out.println("数据文件为空，创建默认数据");
                    createDefaultTrains();
                    saveCurrentData();
                }
            } else {
                System.out.println("初始数据文件不存在，创建默认数据");
                createDefaultTrains();
                saveCurrentData();
            }

            // 🔧 新增：加载完成后尝试同步到核心系统
            if (!trains.isEmpty()) {
                new Thread(() -> {
                    try {
                        Thread.sleep(3000); // 等待连接稳定
                        System.out.println("🔄 尝试同步初始车次数据到核心系统...");
                        syncAllTrainsToCore();
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }).start();
            }
        } catch (IOException e) {
            System.out.println("文件操作失败，创建默认数据: " + e.getMessage());
            createDefaultTrains();
        } catch (Exception e) {
            System.out.println("解析初始数据失败，创建默认数据: " + e.getMessage());
            e.printStackTrace();
            createDefaultTrains();
        }
    }

    /**
     * 创建默认车次数据 - 适配新的Train类结构
     */
    private void createDefaultTrains() {
        // 创建一些默认车次数据，使用新的Train类构造方法
        Train train1 = new Train(
                "G101", "京沪高铁", "北京南", "上海虹桥",
                "08:00", "13:00", "2024-01-15", "高铁", 330
        );
        train1.setBasePrice(553.0);
        Map<String, Integer> inventory1 = new HashMap<>();
        inventory1.put("二等座", 200);
        inventory1.put("一等座", 100);
        inventory1.put("商务座", 30);
        train1.setSeatInventory(inventory1);

        Train train2 = new Train(
                "G102", "京沪高铁", "北京南", "上海虹桥",
                "10:00", "15:00", "2024-01-15", "高铁", 280
        );
        train2.setBasePrice(553.0);
        Map<String, Integer> inventory2 = new HashMap<>();
        inventory2.put("二等座", 180);
        inventory2.put("一等座", 80);
        inventory2.put("商务座", 20);
        train2.setSeatInventory(inventory2);

        Train train3 = new Train(
                "G103", "京沪高铁", "北京南", "上海虹桥",
                "12:00", "17:00", "2024-01-15", "高铁", 225
        );
        train3.setBasePrice(553.0);
        Map<String, Integer> inventory3 = new HashMap<>();
        inventory3.put("二等座", 150);
        inventory3.put("一等座", 60);
        inventory3.put("商务座", 15);
        train3.setSeatInventory(inventory3);

        trains.put(train1.getTrainId(), train1);
        trains.put(train2.getTrainId(), train2);
        trains.put(train3.getTrainId(), train3);

        System.out.println("创建默认数据完成，共 " + trains.size() + " 个车次");
    }

    @Override
    public void saveCurrentData() {
        try {
            // 将Map转换为List进行序列化
            List<Train> trainList = new ArrayList<>(trains.values());
            String data = JsonUtils.toPrettyJson(trainList);

            // 确保目录存在
            Files.createDirectories(Paths.get(SourceConfig.INITIAL_DATA_FILE).getParent());

            Files.write(Paths.get(Paths.get(SourceConfig.INITIAL_DATA_FILE).toUri()), data.getBytes());
            System.out.println("数据保存完成，共保存 " + trainList.size() + " 个车次");
        } catch (IOException e) {
            System.out.println("数据保存失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public List<Train> getAllTrains() {
        return new ArrayList<>(trains.values());
    }

    @Override
    public Train getTrainById(String trainId) {
        return trains.get(trainId);
    }

    @Override
    public boolean addNewTrain(Train train) {
        if (train == null || train.getTrainId() == null || train.getTrainId().trim().isEmpty()) {
            System.out.println("车次ID不能为空");
            return false;
        }

        if (trains.containsKey(train.getTrainId())) {
            System.out.println("车次已存在: " + train.getTrainId());
            return false;
        }

        // 确保库存不为null
        if (train.getSeatInventory() == null) {
            train.setSeatInventory(new HashMap<>());
        }

        // 设置默认值
        if (train.getTravelDate() == null) {
            train.setTravelDate("2024-01-15"); // 默认日期
        }
        if (train.getTrainType() == null) {
            train.setTrainType("高铁"); // 默认类型
        }
        if (train.getTotalSeats() == 0) {
            // 计算总座位数
            int totalSeats = train.getSeatInventory().values().stream().mapToInt(Integer::intValue).sum();
            train.setTotalSeats(totalSeats);
        }

        trains.put(train.getTrainId(), train);
        System.out.println("新增车次: " + train.getTrainId() + " - " + train.getTrainName());

        // 同步到核心系统
        syncTrainInfoToCore(train);
        return true;
    }

    @Override
    public boolean updateTrain(Train train) {
        if (train == null || train.getTrainId() == null) {
            System.out.println("车次信息不完整");
            return false;
        }

        if (!trains.containsKey(train.getTrainId())) {
            System.out.println("车次不存在: " + train.getTrainId());
            return false;
        }

        trains.put(train.getTrainId(), train);
        System.out.println("更新车次: " + train.getTrainId());

        // 同步到核心系统
        syncTrainInfoToCore(train);
        return true;
    }

    @Override
    public boolean deleteTrain(String trainId) {
        if (!trains.containsKey(trainId)) {
            System.out.println("车次不存在: " + trainId);
            return false;
        }

        Train removed = trains.remove(trainId);
        System.out.println("删除车次: " + trainId + " - " + (removed != null ? removed.getTrainName() : ""));
        return true;
    }

    @Override
    public boolean addTicketsToTrain(String trainId, String seatType, int count) {
        Train train = trains.get(trainId);
        if (train == null) {
            System.out.println("车次不存在: " + trainId);
            return false;
        }

        if (count <= 0) {
            System.out.println("增加的票数必须大于0");
            return false;
        }

        Map<String, Integer> inventory = train.getSeatInventory();
        if (inventory == null) {
            inventory = new HashMap<>();
            train.setSeatInventory(inventory);
        }

        int current = inventory.getOrDefault(seatType, 0);
        inventory.put(seatType, current + count);

        // 更新总座位数
        updateTotalSeats(train);

        System.out.println("向车次 " + trainId + " 的 " + seatType + " 增加 " + count + " 张票，当前余票: " + inventory.get(seatType));

        // 同步到核心系统
        syncTrainInfoToCore(train);
        return true;
    }

    @Override
    public boolean reduceTicketsFromTrain(String trainId, String seatType, int count) {
        Train train = trains.get(trainId);
        if (train == null) {
            System.out.println("车次不存在: " + trainId);
            return false;
        }

        if (count <= 0) {
            System.out.println("减少的票数必须大于0");
            return false;
        }

        Map<String, Integer> inventory = train.getSeatInventory();
        if (inventory == null) {
            System.out.println("车次库存为空");
            return false;
        }

        int current = inventory.getOrDefault(seatType, 0);
        if (current < count) {
            System.out.println("余票不足: 当前 " + seatType + " 余票 " + current + " 张，需要减少 " + count + " 张");
            return false;
        }

        inventory.put(seatType, current - count);

        // 更新总座位数
        updateTotalSeats(train);

        System.out.println("从车次 " + trainId + " 的 " + seatType + " 减少 " + count + " 张票，当前余票: " + inventory.get(seatType));

        // 同步到核心系统
        syncTrainInfoToCore(train);
        return true;
    }

    @Override
    public boolean setTicketsForTrain(String trainId, String seatType, int count) {
        Train train = trains.get(trainId);
        if (train == null) {
            System.out.println("车次不存在: " + trainId);
            return false;
        }

        if (count < 0) {
            System.out.println("票数不能为负数");
            return false;
        }

        Map<String, Integer> inventory = train.getSeatInventory();
        if (inventory == null) {
            inventory = new HashMap<>();
            train.setSeatInventory(inventory);
        }

        inventory.put(seatType, count);

        // 更新总座位数
        updateTotalSeats(train);

        System.out.println("设置车次 " + trainId + " 的 " + seatType + " 票数为 " + count);

        // 同步到核心系统
        syncTrainInfoToCore(train);
        return true;
    }

    /**
     * 更新车次的总座位数
     */
    private void updateTotalSeats(Train train) {
        if (train.getSeatInventory() != null) {
            int totalSeats = train.getSeatInventory().values().stream().mapToInt(Integer::intValue).sum();
            train.setTotalSeats(totalSeats);
        }
    }

    @Override
    public Map<String, Integer> getTrainInventory(String trainId) {
        Train train = trains.get(trainId);
        if (train == null) {
            return Collections.emptyMap();
        }

        Map<String, Integer> inventory = train.getSeatInventory();
        return inventory != null ? new HashMap<>(inventory) : Collections.emptyMap();
    }

    @Override
    public int getTotalTicketsCount() {
        int total = 0;
        for (Train train : trains.values()) {
            Map<String, Integer> inventory = train.getSeatInventory();
            if (inventory != null) {
                for (int count : inventory.values()) {
                    total += count;
                }
            }
        }
        return total;
    }

    @Override
    public SocketMessage handleMessage(SocketMessage request) {
        try {
            MessageType type = request.getType();
            Object data = request.getData();

            switch (type) {
                case SYNC_TRAIN_INFO:
                    // 处理车次信息同步
                    return handleSyncTrainInfo(request, data);
                case ADD_NEW_TRAIN:
                    // 处理新增车次
                    return handleAddNewTrain(request, data);
                case QUERY_TRAIN_INVENTORY:
                    // 处理库存查询
                    return handleQueryInventory(request, data);
                case HEARTBEAT:
                    // 处理心跳
                    return handleHeartbeat(request);
                default:
                    return request.createErrorResponse("不支持的消息类型: " + type);
            }
        } catch (Exception e) {
            System.out.println("处理消息时发生错误: " + e.getMessage());
            e.printStackTrace();
            return request.createErrorResponse("处理消息时发生错误: " + e.getMessage());
        }
    }

    private SocketMessage handleSyncTrainInfo(SocketMessage request, Object data) {
        try {
            // 将数据转换为Train对象
            String trainJson = JsonUtils.toJson(data);
            Train train = JsonUtils.safeFromJson(trainJson, Train.class);

            if (train != null && train.getTrainId() != null) {
                trains.put(train.getTrainId(), train);
                System.out.println("同步接收车次信息: " + train.getTrainId());
                return request.createResponse("SYNC_SUCCESS");
            } else {
                return request.createErrorResponse("无效的车次数据");
            }
        } catch (Exception e) {
            return request.createErrorResponse("解析车次数据失败: " + e.getMessage());
        }
    }

    private SocketMessage handleAddNewTrain(SocketMessage request, Object data) {
        try {
            // 将数据转换为Train对象
            String trainJson = JsonUtils.toJson(data);
            Train train = JsonUtils.safeFromJson(trainJson, Train.class);

            if (train != null) {
                boolean success = addNewTrain(train);
                return request.createResponse(success ? "ADD_SUCCESS" : "ADD_FAILED");
            } else {
                return request.createErrorResponse("无效的车次数据格式");
            }
        } catch (Exception e) {
            return request.createErrorResponse("解析车次数据失败: " + e.getMessage());
        }
    }

    private SocketMessage handleQueryInventory(SocketMessage request, Object data) {
        try {
            if (data instanceof String) {
                String trainId = (String) data;
                Map<String, Integer> inventory = getTrainInventory(trainId);
                return request.createResponse(inventory);
            } else if (data instanceof Map) {
                // 如果是Map，尝试提取trainId
                Map<?, ?> dataMap = (Map<?, ?>) data;
                Object trainIdObj = dataMap.get("trainId");
                if (trainIdObj instanceof String) {
                    String trainId = (String) trainIdObj;
                    Map<String, Integer> inventory = getTrainInventory(trainId);
                    return request.createResponse(inventory);
                }
            }
            return request.createErrorResponse("无效的车次ID格式");
        } catch (Exception e) {
            return request.createErrorResponse("查询库存失败: " + e.getMessage());
        }
    }

    private SocketMessage handleHeartbeat(SocketMessage request) {
        // 🔧 修复：更新连接状态
        if (socketAdapter != null && socketAdapter.isConnectedToCore()) {
            this.connectedToCore = true;
        } else {
            this.connectedToCore = false;
        }

        System.out.println("💓 处理心跳，连接状态: " + this.connectedToCore);
        return request.createResponse("HEARTBEAT_ACK");
    }

    @Override
    public boolean syncTrainInfoToCore(Train train) {
        if (socketAdapter == null || !socketAdapter.isConnectedToCore()) {
            System.out.println("⚠️ 未连接到核心系统，无法同步车次信息: " + train.getTrainId());
            return false;
        }

        try {
            SocketMessage syncMessage = new SocketMessage(
                    MessageType.SYNC_TRAIN_INFO,
                    train,
                    "source-system",
                    "ticket-core"
            );

            boolean sent = socketAdapter.sendMessage(syncMessage);
            if (sent) {
                System.out.println("✅ 发送车次同步消息: " + train.getTrainId());
                syncedTrainCount++;
                return true;
            } else {
                System.out.println("❌ 发送车次同步消息失败: " + train.getTrainId());
                return false;
            }
        } catch (Exception e) {
            System.out.println("❌ 发送车次同步消息异常: " + e.getMessage());
            return false;
        }
    }


    @Override
    public boolean syncAllTrainsToCore() {
        // 🔧 修复：增加详细的连接状态诊断
        if (socketAdapter == null) {
            System.out.println("❌ socketAdapter 为 null");
            this.connectedToCore = false;
            return false;
        }

        boolean isConnected = socketAdapter.isConnectedToCore();
        System.out.println("🔍 同步前连接检查: " + isConnected);

        // 同步本地状态
        this.connectedToCore = isConnected;

        if (!isConnected) {
            System.out.println("⚠️ 未连接到核心系统，无法同步车次信息");
            return false;
        }

        System.out.println("🔄 开始同步所有车次到核心系统，共 " + trains.size() + " 个车次");
        boolean allSuccess = true;
        int successCount = 0;

        for (Train train : trains.values()) {
            if (syncTrainInfoToCore(train)) {
                successCount++;
                // 添加延迟，避免消息拥堵
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            } else {
                allSuccess = false;
            }
        }

        System.out.println("✅ 同步完成: 成功 " + successCount + "/" + trains.size());

        // 🔧 修复：同步完成后再次检查连接状态
        this.connectedToCore = socketAdapter.isConnectedToCore();
        System.out.println("🔍 同步后连接状态: " + this.connectedToCore);

        return allSuccess;
    }

    /**
     * 测试数据同步功能
     */
    public void testDataSync() {
        System.out.println("🧪 测试数据同步功能...");

        // 创建一个测试车次
        Train testTrain = new Train(
                "TEST001", "测试车次", "北京", "上海",
                "12:00", "18:00", "2024-01-15", "高铁", 100
        );
        testTrain.setSeatInventory(new HashMap<String, Integer>() {{
            put("二等座", 50);
            put("一等座", 30);
            put("商务座", 20);
        }});

        boolean success = syncTrainInfoToCore(testTrain);
        if (success) {
            System.out.println("✅ 测试数据同步成功");
        } else {
            System.out.println("❌ 测试数据同步失败");
        }
    }

    @Override
    public boolean isConnectedToCore() {
        // 🔧 修复：依赖socketAdapter的实际连接状态，而不是本地变量
        if (socketAdapter != null) {
            boolean actualConnected = socketAdapter.isConnectedToCore();

            // 同步本地状态（保持兼容性）
            if (actualConnected != this.connectedToCore) {
                System.out.println("🔄 同步连接状态: " + this.connectedToCore + " -> " + actualConnected);
                this.connectedToCore = actualConnected;
            }

            return actualConnected;
        }

        // 回退到本地变量
        return connectedToCore;
    }

    @Override
    public int getSyncedTrainCount() {
        return syncedTrainCount;
    }

    @Override
    public String getSystemStatus() {
        // 🔧 修复：使用修复后的连接状态检查
        boolean isConnected = isConnectedToCore();

        return String.format("车次数量: %d, 已同步: %d, 总票数: %d, 连接状态: %s",
                trains.size(), syncedTrainCount, getTotalTicketsCount(),
                isConnected ? "已连接" : "未连接");
    }
}