package com.bupt.ticket.core.ui;

import com.bupt.ticket.common.config.AppConfig;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.common.models.Order;
import com.bupt.ticket.common.models.PurchaseRequest;
import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.core.service.OrderService;
import com.bupt.ticket.core.service.TicketService;
import com.bupt.ticket.core.service.OrderServiceImpl;
import com.bupt.ticket.core.service.TicketServiceImpl;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 票务系统核心监控界面 - 仪表盘式布局
 * 实时监控车次余票、订单状态、系统性能等关键指标
 */
public class TicketCoreUI extends Application {

    // ==================== 服务层依赖 ====================
    private final TicketService ticketService = new TicketServiceImpl();
    private final OrderService orderService = new OrderServiceImpl();

    // ==================== UI组件 ====================
    // 主容器
    private BorderPane root;
    private VBox dashboardContainer;

    // 表格数据
    private ObservableList<Train> trainData = FXCollections.observableArrayList();
    private ObservableList<Order> orderData = FXCollections.observableArrayList();
    private ObservableList<String> logData = FXCollections.observableArrayList();

    // 表格组件
    private TableView<Train> trainTable;
    private TableView<Order> orderTable;
    private ListView<String> logList;

    // 图表组件
    private TableView<TerminalConnectionModel> terminalTable; // ✅ 新增
    private ObservableList<TerminalConnectionModel> terminalData = FXCollections.observableArrayList(); // ✅ 新增数据源

    // 统计标签
    private Label trainStatValue;
    private Label orderStatValue;
    private Label ticketStatValue;

    // 控制组件
    private Button refreshBtn;
    private Button startSystemBtn;
    private Button stopSystemBtn;
    private TextField searchField;
    private ComboBox<String> filterComboBox;

    // 定时任务
    private ScheduledExecutorService scheduler;
    private Timeline autoRefreshTimeline;

    // 🔧 修复：添加缺失的UI组件定义
    private Label statusLabel; // 状态标签
    private Label statusValue; //

    // 日志级别控制
    private static final boolean DEBUG_DATA_LOAD = false; // 数据加载调试信息
    private static final boolean DEBUG_TRAIN_DETAILS = false; // 车次详情调试信息
    private static final boolean DEBUG_ORDER_DETAILS = false; // 订单详情调试信息
    private static final boolean INFO_MAJOR_EVENTS = true; // 主要事件信息

    // ==================== 初始化方法 ====================

    @Override
    public void start(Stage primaryStage) {
        initializeUI(primaryStage);
        setupEventHandlers();
        startAutoRefresh();

         // 🔧 修改：简化初始化，移除测试数据
        addLog("🚀 票务监控系统启动...");
        loadInitialData();

        // 添加系统状态检查
        checkSystemStatus();
    }

    /**
     * 检查系统状态
     */
    private void checkSystemStatus() {
        new Thread(() -> {
            try {
                Thread.sleep(2000); // 等待系统稳定
                Platform.runLater(() -> {
                    List<Train> trains = getRealTimeTrains();
                    if (trains.isEmpty()) {
                        addLog("⚠️ 系统启动完成，等待票源数据同步...");
                    } else {
                        addLog("✅ 系统运行正常，已同步 " + trains.size() + " 个车次");
                    }
                });
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }).start();
    }

    /**
     * 初始化UI界面
     */
    private void initializeUI(Stage primaryStage) {
        // 创建根布局
        root = new BorderPane();
        root.setPadding(new Insets(10));

        // 设置顶部标题栏
        root.setTop(createHeader());

        // 设置中心仪表盘
        dashboardContainer = createDashboard();
        ScrollPane scrollPane = new ScrollPane(dashboardContainer);
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: transparent; -fx-background-color: transparent;");
        root.setCenter(scrollPane);

        // 设置底部状态栏
        root.setBottom(createFooter());

        // 创建场景
        Scene scene = new Scene(root, 1400, 800);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("/styles/core-ui.css")).toExternalForm());

        // 配置主窗口
        primaryStage.setTitle("票务系统监控中心 - 北京邮电大学");
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(e -> cleanup());
        primaryStage.show();

        System.out.println("🎯 票务系统监控界面启动成功");
    }

    // ==================== 界面组件创建方法 ====================

    /**
     * 创建顶部标题栏
     */
    private HBox createHeader() {
        HBox header = new HBox(20);
        header.setPadding(new Insets(15));
        header.setAlignment(Pos.CENTER_LEFT);
        header.setStyle("-fx-background-color: #2c3e50; -fx-text-fill: white;");

        // 系统标题
        Label titleLabel = new Label("🚄 票务系统监控中心");
        titleLabel.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: white;");

        // 系统状态指示器
        HBox statusIndicator = createStatusIndicator();

        // 控制按钮组
        HBox controlButtons = createControlButtons();

        HBox.setHgrow(titleLabel, Priority.ALWAYS);
        header.getChildren().addAll(titleLabel, statusIndicator, controlButtons);

        return header;
    }

    /**
     * 终端连接状态模型 (用于表格显示)
     */
    public static class TerminalConnectionModel {
        private final String clientId;
        private final String type;
        private final String status;
        private final String ipAddress;
        private final String connectTime;
        private final String lastHeartbeat;

        public TerminalConnectionModel(String clientId, String type, String status, String ipAddress, String connectTime, String lastHeartbeat) {
            this.clientId = clientId;
            this.type = type;
            this.status = status;
            this.ipAddress = ipAddress;
            this.connectTime = connectTime;
            this.lastHeartbeat = lastHeartbeat;
        }

        // Getters for PropertyValueFactory
        public String getClientId() { return clientId; }
        public String getType() { return type; }
        public String getStatus() { return status; }
        public String getIpAddress() { return ipAddress; }
        public String getConnectTime() { return connectTime; }
        public String getLastHeartbeat() { return lastHeartbeat; }
    }

    /**
     * 创建系统状态指示器
     */
    private HBox createStatusIndicator() {
        HBox statusBox = new HBox(10);
        statusBox.setAlignment(Pos.CENTER);

        statusLabel = new Label("系统状态:"); // 🔧 修复：赋值给类变量
        statusLabel.setStyle("-fx-text-fill: white;");

        statusValue = new Label("初始化中"); // 🔧 修复：赋值给类变量
        statusValue.setStyle("-fx-text-fill: #f39c12; -fx-font-weight: bold;");
        statusValue.setId("system-status");

        statusBox.getChildren().addAll(statusLabel, statusValue);
        return statusBox;
    }

    /**
     * 创建控制按钮组
     */
    private HBox createControlButtons() {
        HBox buttonBox = new HBox(10);
        buttonBox.setAlignment(Pos.CENTER);

        // 刷新按钮
        refreshBtn = new Button("🔄 刷新");
        refreshBtn.setStyle("-fx-background-color: #3498db; -fx-text-fill: white;");

        // 系统控制按钮
        startSystemBtn = new Button("▶️ 启动系统");
        startSystemBtn.setStyle("-fx-background-color: #2ecc71; -fx-text-fill: white;");

        stopSystemBtn = new Button("⏹️ 停止系统");
        stopSystemBtn.setStyle("-fx-background-color: #e74c3c; -fx-text-fill: white;");
        stopSystemBtn.setDisable(true);

        buttonBox.getChildren().addAll(refreshBtn, startSystemBtn, stopSystemBtn);
        return buttonBox;
    }

    /**
     * 创建主仪表盘
     */
    private VBox createDashboard() {
        VBox dashboard = new VBox(20);
        dashboard.setPadding(new Insets(20));
        dashboard.setStyle("-fx-background-color: #ecf0f1;");

        // 🔧 修改：第一行 - 统计卡片和饼图并排
        HBox topRow = createTopRow();

        // 第二行：数据表格区域
        HBox tablesRow = createTablesArea();

        // 第三行：日志区域
        VBox logsArea = createLogsArea();

        dashboard.getChildren().addAll(topRow, tablesRow, logsArea);
//        dashboard.getChildren().addAll(topRow, tablesRow);
        return dashboard;
    }

    /**
     * 创建终端连接状态表格
     */
    private TableView<TerminalConnectionModel> createTerminalTable() {
        terminalTable = new TableView<>();
        terminalTable.setItems(terminalData);
        terminalTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY); // 列宽自适应

        // 终端ID列
        TableColumn<TerminalConnectionModel, String> idCol = new TableColumn<>("终端ID");
        idCol.setCellValueFactory(new PropertyValueFactory<>("clientId"));

        // 类型列
        TableColumn<TerminalConnectionModel, String> typeCol = new TableColumn<>("类型");
        typeCol.setCellValueFactory(new PropertyValueFactory<>("type"));

        // 状态列
        TableColumn<TerminalConnectionModel, String> statusCol = new TableColumn<>("状态");
        statusCol.setCellValueFactory(new PropertyValueFactory<>("status"));
        // 状态列颜色渲染
        statusCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if (item.equals("在线")) {
                        setStyle("-fx-text-fill: green; -fx-font-weight: bold;");
                    } else {
                        setStyle("-fx-text-fill: red;");
                    }
                }
            }
        });

        // IP地址列
        TableColumn<TerminalConnectionModel, String> ipCol = new TableColumn<>("IP地址");
        ipCol.setCellValueFactory(new PropertyValueFactory<>("ipAddress"));

        // 心跳列
        TableColumn<TerminalConnectionModel, String> heartbeatCol = new TableColumn<>("最后心跳");
        heartbeatCol.setCellValueFactory(new PropertyValueFactory<>("lastHeartbeat"));

        terminalTable.getColumns().addAll(idCol, typeCol, statusCol, ipCol, heartbeatCol);

        return terminalTable;
    }

    /**
     * 创建顶部行：统计卡片 + 订单状态分布图
     */
    private HBox createTopRow() {
        HBox topRow = new HBox(20);
        topRow.setAlignment(Pos.CENTER_LEFT); // 🔧 改为靠左对齐
        topRow.setPrefHeight(220); // 🔧 限制整个行的高度
        topRow.setMaxHeight(220);

        // 左侧：统计卡片容器
        HBox statsContainer = createStatsCards();
//        statsContainer.setPrefHeight(180); // 🔧 限制统计卡片高度
        statsContainer.setAlignment(Pos.CENTER);

        // 右侧：终端连接状态表 (替代原来的饼图)
        // 使用 VBox 包装 TableView
        VBox terminalListContainer = createTableContainer("在线终端监控", createTerminalTable());
        terminalListContainer.setPrefSize(650, 250); // 限制大小

        // 设置弹性布局
        HBox.setHgrow(statsContainer, Priority.ALWAYS);
        HBox.setHgrow(terminalListContainer, Priority.ALWAYS);

        topRow.getChildren().addAll(statsContainer, terminalListContainer);
        return topRow;
    }

    /**
     * 创建统计卡片行
     */
    private HBox createStatsCards() {
        HBox statsRow = new HBox(15);
        statsRow.setAlignment(Pos.CENTER_LEFT);

        // 车次统计卡片
        VBox trainStats = createStatCard("📊 车次统计", "0", "个车次在线", "#3498db");

        // 订单统计卡片
        VBox orderStats = createStatCard("📦 订单统计", "0", "个订单", "#2ecc71");

        // 票务统计卡片
        VBox ticketStats = createStatCard("🎫 票务统计", "0", "张票已售出", "#e67e22");

        statsRow.getChildren().addAll(trainStats, orderStats, ticketStats);
        return statsRow;
    }

    /**
     * 创建单个统计卡片
     */
    private VBox createStatCard(String title, String initialValue, String description, String color) {
        VBox card = new VBox(10);
        card.setPadding(new Insets(20));
        card.setAlignment(Pos.CENTER);
        card.setStyle(String.format(
                "-fx-background-color: white; -fx-border-color: %s; -fx-border-width: 2px; -fx-border-radius: 5px; -fx-background-radius: 5px;",
                color
        ));
        card.setPrefSize(200, 120);

        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        // 🔧 修改：根据标题设置对应的成员变量
        Label valueLabel = new Label(initialValue);
        valueLabel.setStyle(String.format("-fx-font-size: 28px; -fx-font-weight: bold; -fx-text-fill: %s;", color));

        // 根据标题设置对应的成员变量
        switch (title) {
            case "📊 车次统计":
                trainStatValue = valueLabel;
                break;
            case "📦 订单统计":
                orderStatValue = valueLabel;
                break;
            case "🎫 票务统计":
                ticketStatValue = valueLabel;
                break;
        }

        Label descLabel = new Label(description);
        descLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #7f8c8d;");

        card.getChildren().addAll(titleLabel, valueLabel, descLabel);
        return card;
    }


    /**
     * 创建图表容器
     */
    private VBox createChartContainer(String title, Chart chart) {
        VBox container = new VBox(10);
        container.setPadding(new Insets(15));
        container.setStyle("-fx-background-color: white; -fx-border-radius: 5px; -fx-background-radius: 5px;");

        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        chart.setPrefSize(380, 250);
        container.getChildren().addAll(titleLabel, chart);

        return container;
    }

    /**
     * 创建表格区域
     */
    private HBox createTablesArea() {
        HBox tablesRow = new HBox(15);
        tablesRow.setAlignment(Pos.CENTER);

        // 车次余票表格
        VBox trainTableContainer = createTableContainer("车次余票信息", createTrainTable());
        trainTableContainer.setPrefWidth(600);

        // 订单信息表格
        VBox orderTableContainer = createTableContainer("订单状态信息", createOrderTable());
        orderTableContainer.setPrefWidth(600);

        HBox.setHgrow(trainTableContainer, Priority.ALWAYS);
        HBox.setHgrow(orderTableContainer, Priority.ALWAYS);
        tablesRow.getChildren().addAll(trainTableContainer, orderTableContainer);

        return tablesRow;
    }

    /**
     * 创建表格容器
     */
    private VBox createTableContainer(String title, TableView<?> table) {
        VBox container = new VBox(10);
        container.setPadding(new Insets(15));
        container.setStyle("-fx-background-color: white; -fx-border-radius: 5px; -fx-background-radius: 5px;");

        HBox headerBox = new HBox(10);
        headerBox.setAlignment(Pos.CENTER_LEFT);

        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        // 搜索和筛选组件
        HBox filterBox = createTableFilters();

        HBox.setHgrow(titleLabel, Priority.ALWAYS);
        headerBox.getChildren().addAll(titleLabel, filterBox);

        table.setPrefHeight(300);
        container.getChildren().addAll(headerBox, table);

        return container;
    }

    /**
     * 创建表格筛选组件
     */
    private HBox createTableFilters() {
        HBox filterBox = new HBox(10);
        filterBox.setAlignment(Pos.CENTER_RIGHT);

        searchField = new TextField();
        searchField.setPromptText("搜索...");
        searchField.setPrefWidth(150);

        filterComboBox = new ComboBox<>();
        filterComboBox.setPromptText("筛选");
        filterComboBox.setPrefWidth(120);

        filterBox.getChildren().addAll(searchField, filterComboBox);
        return filterBox;
    }

    /**
     * 创建车次余票表格
     */
    private TableView<Train> createTrainTable() {
        trainTable = new TableView<>();
        trainTable.setItems(trainData);

        // 车次号列
        TableColumn<Train, String> trainIdCol = new TableColumn<>("车次号");
        trainIdCol.setCellValueFactory(new PropertyValueFactory<>("trainId"));
        trainIdCol.setPrefWidth(100);

        // 车次名称列
        TableColumn<Train, String> trainNameCol = new TableColumn<>("车次名称");
        trainNameCol.setCellValueFactory(new PropertyValueFactory<>("trainName"));
        trainNameCol.setPrefWidth(120);

        // 始发站列
        TableColumn<Train, String> fromStationCol = new TableColumn<>("始发站");
        fromStationCol.setCellValueFactory(new PropertyValueFactory<>("fromStation"));
        fromStationCol.setPrefWidth(80);

        // 终到站列
        TableColumn<Train, String> toStationCol = new TableColumn<>("终到站");
        toStationCol.setCellValueFactory(new PropertyValueFactory<>("toStation"));
        toStationCol.setPrefWidth(80);

        // 余票信息列（动态创建）
        TableColumn<Train, String> inventoryCol = new TableColumn<>("余票信息");
        inventoryCol.setCellValueFactory(cellData -> {
            Train train = cellData.getValue();
            StringBuilder inventory = new StringBuilder();
            if (train.getSeatInventory() != null) {
                for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
                    inventory.append(entry.getKey()).append(":").append(entry.getValue()).append(" ");
                }
            }
            return new javafx.beans.property.SimpleStringProperty(inventory.toString());
        });
        inventoryCol.setPrefWidth(200);

        trainTable.getColumns().addAll(trainIdCol, trainNameCol, fromStationCol, toStationCol, inventoryCol);

        // 设置双击查看详情
        trainTable.setRowFactory(tv -> {
            TableRow<Train> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    showTrainDetails(row.getItem());
                }
            });
            return row;
        });

        return trainTable;
    }

    /**
     * 创建订单信息表格
     */
    private TableView<Order> createOrderTable() {
        orderTable = new TableView<>();
        orderTable.setItems(orderData);

        // 订单ID列
        TableColumn<Order, String> orderIdCol = new TableColumn<>("订单ID");
        orderIdCol.setCellValueFactory(new PropertyValueFactory<>("orderId"));
        orderIdCol.setPrefWidth(120);

        // 终端ID列
        TableColumn<Order, String> terminalIdCol = new TableColumn<>("终端ID");
        terminalIdCol.setCellValueFactory(new PropertyValueFactory<>("terminalId"));
        terminalIdCol.setPrefWidth(100);

        // 车次号列
        TableColumn<Order, String> trainIdCol = new TableColumn<>("车次号");
        trainIdCol.setCellValueFactory(cellData -> {
            Order order = cellData.getValue();
            String trainId = order.getRequest() != null ? order.getRequest().getTrainId() : "N/A";
            return new javafx.beans.property.SimpleStringProperty(trainId);
        });
        trainIdCol.setPrefWidth(80);

        // 状态列
        TableColumn<Order, String> statusCol = new TableColumn<>("状态");
        statusCol.setCellValueFactory(cellData -> {
            Order order = cellData.getValue();
            return new javafx.beans.property.SimpleStringProperty(order.getStatus().getDescription());
        });
        statusCol.setPrefWidth(80);

        // 创建时间列
        TableColumn<Order, String> createTimeCol = new TableColumn<>("创建时间");
        createTimeCol.setCellValueFactory(cellData -> {
            Order order = cellData.getValue();
            String time = order.getCreateTime() != null ?
                    order.getCreateTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")) : "N/A";
            return new javafx.beans.property.SimpleStringProperty(time);
        });
        createTimeCol.setPrefWidth(80);

        // 金额列
        TableColumn<Order, String> amountCol = new TableColumn<>("金额");
        amountCol.setCellValueFactory(cellData -> {
            Order order = cellData.getValue();
            return new javafx.beans.property.SimpleStringProperty(String.format("¥%.2f", order.getTotalAmount()));
        });
        amountCol.setPrefWidth(80);

        orderTable.getColumns().addAll(orderIdCol, terminalIdCol, trainIdCol, statusCol, createTimeCol, amountCol);

        // 设置双击查看详情
        orderTable.setRowFactory(tv -> {
            TableRow<Order> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && (!row.isEmpty())) {
                    showOrderDetails(row.getItem());
                }
            });
            return row;
        });

        return orderTable;
    }

    /**
     * 创建日志区域
     */
    private VBox createLogsArea() {
        VBox logsContainer = new VBox(10);
        logsContainer.setPadding(new Insets(15));
        logsContainer.setStyle("-fx-background-color: white; -fx-border-radius: 5px; -fx-background-radius: 5px;");

        HBox logsHeader = new HBox(10);
        logsHeader.setAlignment(Pos.CENTER_LEFT);

        Label logsTitle = new Label("📋 系统日志");
        logsTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        Button clearLogsBtn = new Button("清空日志");
        clearLogsBtn.setOnAction(e -> logData.clear());

        HBox.setHgrow(logsTitle, Priority.ALWAYS);
        logsHeader.getChildren().addAll(logsTitle, clearLogsBtn);

        // 日志列表
        logList = new ListView<>(logData);
        logList.setPrefHeight(200);
        logList.setStyle("-fx-font-family: 'Monospace'; -fx-font-size: 12px;");

        logsContainer.getChildren().addAll(logsHeader, logList);
        return logsContainer;
    }

    /**
     * 创建底部状态栏
     */
    private HBox createFooter() {
        HBox footer = new HBox(10);
        footer.setPadding(new Insets(10));
        footer.setAlignment(Pos.CENTER);
        footer.setStyle("-fx-background-color: #34495e; -fx-text-fill: white;");

        Label statusLabel = new Label();
        statusLabel.setStyle("-fx-text-fill: white;");
        statusLabel.setText("最后更新: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        statusLabel.setId("last-update-time");

        ProgressIndicator refreshProgress = new ProgressIndicator();
        refreshProgress.setVisible(false);
        refreshProgress.setId("refresh-progress");

        HBox.setHgrow(statusLabel, Priority.ALWAYS);
        footer.getChildren().addAll(statusLabel, refreshProgress);

        return footer;
    }

    // ==================== 事件处理方法 ====================

    /**
     * 设置事件处理器
     */
    private void setupEventHandlers() {
        // 刷新按钮事件
        refreshBtn.setOnAction(e -> refreshData(false));

        // 系统控制按钮事件
        startSystemBtn.setOnAction(e -> startSystem());
        stopSystemBtn.setOnAction(e -> stopSystem());

        // 搜索框事件
        searchField.textProperty().addListener((observable, oldValue, newValue) -> {
            filterTableData(newValue);
        });
    }

    /**
     * 刷新数据（支持区分手动/自动刷新）
     * @param isAutoRefresh 是否为自动刷新
     */
    private void refreshData(boolean isAutoRefresh) {
        Platform.runLater(() -> {
            showRefreshProgress(true);
            loadAllData();

            // 🔧 修改：根据刷新类型显示不同信息
            if (isAutoRefresh) {
                addLog("🔄 自动刷新数据完成");
            } else {
                addLog("🔄 手动刷新数据完成");
            }

            showRefreshProgress(false);
        });
    }

    /**
     * 启动系统
     */
    private void startSystem() {
        // 这里应该调用系统的启动方法
        addLog("🚀 启动票务系统...");
        startSystemBtn.setDisable(true);
        stopSystemBtn.setDisable(false);
        updateSystemStatus("运行中", "#2ecc71");
        addLog("✅ 票务系统启动成功");
    }

    /**
     * 停止系统
     */
    private void stopSystem() {
        // 这里应该调用系统的停止方法
        addLog("🛑 停止票务系统...");
        stopSystemBtn.setDisable(true);
        startSystemBtn.setDisable(false);
        updateSystemStatus("已停止", "#e74c3c");
        addLog("✅ 票务系统已停止");
    }

    /**
     * 过滤表格数据
     */
    private void filterTableData(String filterText) {
        if (filterText == null || filterText.isEmpty()) {
            trainTable.setItems(trainData);
            orderTable.setItems(orderData);
            return;
        }

        // 过滤车次表格
        FilteredList<Train> filteredTrains = getTrains(filterText);

        // 过滤订单表格
        FilteredList<Order> filteredOrders = new FilteredList<>(orderData);
        filteredOrders.setPredicate(order ->
                order.getOrderId().toLowerCase().contains(filterText.toLowerCase()) ||
                        order.getTerminalId().toLowerCase().contains(filterText.toLowerCase()) ||
                        (order.getRequest() != null && order.getRequest().getTrainId().toLowerCase().contains(filterText.toLowerCase())) ||
                        order.getStatus().getDescription().toLowerCase().contains(filterText.toLowerCase())
        );

        trainTable.setItems(new SortedList<>(filteredTrains));
        orderTable.setItems(new SortedList<>(filteredOrders));
    }

    private FilteredList<Train> getTrains(String filterText) {
        FilteredList<Train> filteredTrains = new FilteredList<>(trainData);
        filteredTrains.setPredicate(train ->
                train.getTrainId().toLowerCase().contains(filterText.toLowerCase()) ||
                        (train.getTrainName() != null && train.getTrainName().toLowerCase().contains(filterText.toLowerCase())) ||
                        (train.getFromStation() != null && train.getFromStation().toLowerCase().contains(filterText.toLowerCase())) ||
                        (train.getToStation() != null && train.getToStation().toLowerCase().contains(filterText.toLowerCase()))
        );
        return filteredTrains;
    }

    // ==================== 数据加载和更新方法 ====================

    /**
     * 加载初始数据
     */
    private void loadInitialData() {
        addLog("📊 初始化监控数据...");
        loadAllData();
        addLog("✅ 监控界面初始化完成");
    }

    /**
     * 加载所有数据
     */
    private void loadAllData() {
        try {
            // 🔧 修复：分别获取车次和订单数据
            List<Train> trains = getRealTimeTrains();
            List<Order> allOrders = getRealTimeOrders();

            // 新增：获取实时终端连接数据
            List<TerminalConnectionModel> activeTerminals = getRealTimeTerminals();

            Platform.runLater(() -> {
                // 更新车次数据
                trainData.setAll(trains);
                updateTrainStats(trains.size());

                // 更新订单数据
                orderData.setAll(allOrders);
                updateOrderStats(allOrders.size());
                // 更新终端表格
                terminalData.setAll(activeTerminals); // 刷新列表

                // 更新最后刷新时间
                updateLastRefreshTime();

                // 🔧 优化：减少日志频率，只在数据变化或主要事件时输出
                if (INFO_MAJOR_EVENTS) {
                    // 只在数据有变化或特定条件下输出
                    boolean hasDataChange = trains.size() != trainData.size() ||
                            allOrders.size() != orderData.size();

                    if (hasDataChange || System.currentTimeMillis() % 30000 < 1000) { // 每30秒输出一次状态
                        addLog("数据同步完成 - 车次: " + trains.size() + ", 订单: " + allOrders.size());
                    }
                }

                // 更新界面状态
                updateUISyncStatus(trains.size() > 0);
            });

        } catch (Exception e) {
            Platform.runLater(() -> {
                addLog("❌ 数据加载失败: " + e.getMessage());
                updateUISyncStatus(false);
            });
        }
    }

    // 🔧 辅助方法：从 Server 获取数据并转换
    private List<TerminalConnectionModel> getRealTimeTerminals() {
        List<TerminalConnectionModel> list = new ArrayList<>();

        // 调用 TicketServer 的静态方法获取 ClientHandler 列表
        // 注意：这里需要导入 com.bupt.ticket.core.socket.TicketServer 和 ClientHandler
        List<com.bupt.ticket.core.socket.ClientHandler> handlers =
                com.bupt.ticket.core.socket.TicketServer.getAllClients();

        for (com.bupt.ticket.core.socket.ClientHandler handler : handlers) {
            if (handler == null) continue;

            String id = handler.getClientId() != null ? handler.getClientId() : "未知";
            String type = handler.getClientType() != null ? handler.getClientType() : "未注册";
            boolean isAlive = handler.isConnected() && !handler.isHeartbeatTimeout();
            String status = isAlive ? "在线" : "超时/离线";

            // 格式化时间
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("HH:mm:ss");
            String connectTime = handler.getConnectTime() != null ? handler.getConnectTime().format(formatter) : "-";
            String heartbeat = handler.getLastHeartbeat() != null ? handler.getLastHeartbeat().format(formatter) : "-";

            // 这里的 IP 获取需要 ClientHandler 暴露 getClientSocket() 或直接暴露 ip 字符串
            // 假设 ClientHandler.toString() 或 getClientInfo() 里有 IP，或者我们无法直接获取 Socket
            // 为了简单，我们暂时填 "-" 或者修改 ClientHandler 增加 getIp() 方法
            String ip = "-";

            list.add(new TerminalConnectionModel(id, type, status, ip, connectTime, heartbeat));
        }
        return list;
    }

    /**
     * 更新UI同步状态显示
     */
    private void updateUISyncStatus(boolean hasData) {
        Platform.runLater(() -> {
            if (hasData) {
                // 🔧 修复：使用正确的变量名
                if (statusValue != null) {
                    statusValue.setText("数据同步正常 (" + trainData.size() + "个车次)");
                    statusValue.setStyle("-fx-text-fill: #2ecc71; -fx-font-weight: bold;");
                }
                if (statusLabel != null) {
                    statusLabel.setText("系统状态: 数据同步正常");
                    statusLabel.setStyle("-fx-text-fill: #2ecc71; -fx-font-weight: bold;");
                }
            } else {
                // 🔧 修复：使用正确的变量名
                if (statusValue != null) {
                    statusValue.setText("等待数据同步...");
                    statusValue.setStyle("-fx-text-fill: #e74c3c; -fx-font-weight: bold;");
                }
                if (statusLabel != null) {
                    statusLabel.setText("系统状态: 等待数据同步");
                    statusLabel.setStyle("-fx-text-fill: #e74c3c; -fx-font-weight: bold;");
                }
            }
        });
    }

    /**
     * 更新最后刷新时间
     */
    private void updateLastRefreshTime() {
        Platform.runLater(() -> {
            Label lastUpdate = (Label) root.lookup("#last-update-time");
            if (lastUpdate != null) {
                String time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                lastUpdate.setText("最后同步: " + time + " | 车次: " + trainData.size() + " | 订单: " + orderData.size());
            }
        });
    }

    /**
     * 更新车次统计
     */
    private void updateTrainStats(int trainCount) {
        Platform.runLater(() -> {
            // 🔧 修改：直接使用成员变量，而不是查找
            if (trainStatValue != null) {
                trainStatValue.setText(String.valueOf(trainCount));
            } else {
                // 备用方案：仍然尝试查找
                Label statLabel = (Label) root.lookup("#stat-车次统计");
                if (statLabel != null) {
                    statLabel.setText(String.valueOf(trainCount));
                }
            }
        });
    }

    /**
     * 更新订单统计
     */
    private void updateOrderStats(int orderCount) {
        Platform.runLater(() -> {
            // 更新订单总数
            if (orderStatValue != null) {
                orderStatValue.setText(String.valueOf(orderCount));
            }

            // 更新票务统计（活跃订单数）
            long activeOrders = orderData.stream()
                    .filter(order -> order.getStatus() == OrderStatus.PAID)
                    .count();

            if (ticketStatValue != null) {
                ticketStatValue.setText(String.valueOf(activeOrders));
            }
        });
    }


    /**
     * 更新系统状态显示
     */
    private void updateSystemStatus(String status, String color) {
        Platform.runLater(() -> {
            Label statusLabel = (Label) root.lookup("#system-status");
            if (statusLabel != null) {
                statusLabel.setText(status);
                statusLabel.setStyle("-fx-text-fill: " + color + "; -fx-font-weight: bold;");
            }
        });
    }

    /**
     * 显示刷新进度
     */
    private void showRefreshProgress(boolean show) {
        Platform.runLater(() -> {
            ProgressIndicator progress = (ProgressIndicator) root.lookup("#refresh-progress");
            if (progress != null) {
                progress.setVisible(show);
            }
        });
    }

    // ==================== 详情弹窗方法 ====================

    /**
     * 显示车次详情
     */
    private void showTrainDetails(Train train) {
        Stage detailStage = new Stage();
        detailStage.setTitle("车次详情 - " + train.getTrainId());

        VBox detailBox = new VBox(15);
        detailBox.setPadding(new Insets(20));
        detailBox.setAlignment(Pos.TOP_LEFT);

        // 基本信息
        Label titleLabel = new Label("车次基本信息");
        titleLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(10);
        infoGrid.setVgap(10);
        infoGrid.setPadding(new Insets(10));

        addGridRow(infoGrid, 0, "车次号:", train.getTrainId());
        addGridRow(infoGrid, 1, "车次名称:", train.getTrainName() != null ? train.getTrainName() : "N/A");
        addGridRow(infoGrid, 2, "始发站:", train.getFromStation() != null ? train.getFromStation() : "N/A");
        addGridRow(infoGrid, 3, "终到站:", train.getToStation() != null ? train.getToStation() : "N/A");
        addGridRow(infoGrid, 4, "发车时间:", train.getDepartureTime() != null ? train.getDepartureTime() : "N/A");
        addGridRow(infoGrid, 5, "到达时间:", train.getArrivalTime() != null ? train.getArrivalTime() : "N/A");

        // 余票信息
        Label inventoryLabel = new Label("余票信息");
        inventoryLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        VBox inventoryBox = new VBox(5);
        if (train.getSeatInventory() != null && !train.getSeatInventory().isEmpty()) {
            for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
                HBox seatRow = new HBox(10);
                Label seatLabel = new Label(entry.getKey() + ":");
                seatLabel.setStyle("-fx-font-weight: bold;");
                Label countLabel = new Label(entry.getValue() + " 张");
                seatRow.getChildren().addAll(seatLabel, countLabel);
                inventoryBox.getChildren().add(seatRow);
            }
        } else {
            inventoryBox.getChildren().add(new Label("暂无余票信息"));
        }

        detailBox.getChildren().addAll(titleLabel, infoGrid, inventoryLabel, inventoryBox);

        Scene scene = new Scene(detailBox, 400, 400);
        detailStage.setScene(scene);
        detailStage.show();

        addLog("查看车次详情: " + train.getTrainId());
    }

    /**
     * 显示订单详情
     */
    private void showOrderDetails(Order order) {
        Stage detailStage = new Stage();
        detailStage.setTitle("订单详情 - " + order.getOrderId());

        VBox detailBox = new VBox(15);
        detailBox.setPadding(new Insets(20));
        detailBox.setAlignment(Pos.TOP_LEFT);

        // 基本信息
        Label titleLabel = new Label("订单详细信息");
        titleLabel.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        GridPane infoGrid = new GridPane();
        infoGrid.setHgap(10);
        infoGrid.setVgap(10);
        infoGrid.setPadding(new Insets(10));

        addGridRow(infoGrid, 0, "订单ID:", order.getOrderId());
        addGridRow(infoGrid, 1, "终端ID:", order.getTerminalId());
        addGridRow(infoGrid, 2, "订单状态:", order.getStatus().getDescription());
        addGridRow(infoGrid, 3, "创建时间:", order.getCreateTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        addGridRow(infoGrid, 4, "订单金额:", String.format("¥%.2f", order.getTotalAmount()));

        if (order.getRequest() != null) {
            addGridRow(infoGrid, 5, "车次号:", order.getRequest().getTrainId());
            addGridRow(infoGrid, 6, "席位类型:", order.getRequest().getSeatType());
            addGridRow(infoGrid, 7, "购票人数:", String.valueOf(order.getRequest().getPassengerCount()));
        }

        if (order.getPayTime() != null) {
            addGridRow(infoGrid, 8, "支付时间:", order.getPayTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        }

        if (order.getLockTimeout() != null) {
            addGridRow(infoGrid, 9, "锁票超时:", order.getLockTimeout().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
        }

        detailBox.getChildren().addAll(titleLabel, infoGrid);

        Scene scene = new Scene(detailBox, 500, 400);
        detailStage.setScene(scene);
        detailStage.show();

        addLog("查看订单详情: " + order.getOrderId());
    }

    /**
     * 添加网格行
     */
    private void addGridRow(GridPane grid, int row, String label, String value) {
        Label keyLabel = new Label(label);
        keyLabel.setStyle("-fx-font-weight: bold;");
        Label valueLabel = new Label(value);

        grid.add(keyLabel, 0, row);
        grid.add(valueLabel, 1, row);
    }

    // ==================== 日志管理方法 ====================

    /**
     * 添加日志
     */
    private void addLog(String message) {
        Platform.runLater(() -> {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
            logData.add("[" + timestamp + "] " + message);

            // 自动滚动到最后
            logList.scrollTo(logData.size() - 1);

            // 限制日志数量
            if (logData.size() > 100) {
                logData.remove(0, 50);
            }
        });
    }

    // ==================== 定时任务管理 ====================

    /**
     * 启动自动刷新
     */
    private void startAutoRefresh() {
        // 使用Timeline进行UI线程安全的定时刷新
        autoRefreshTimeline = new Timeline(
                new javafx.animation.KeyFrame(
                        Duration.seconds(AppConfig.Business.UI_REFRESH_INTERVAL),
                        e -> refreshData(true)
                )
        );
        autoRefreshTimeline.setCycleCount(javafx.animation.Animation.INDEFINITE);
        autoRefreshTimeline.play();

        addLog("🔄 自动刷新已启动 (" + AppConfig.Business.UI_REFRESH_INTERVAL + "秒间隔)");
    }

    /**
     * 清理资源
     */
    private void cleanup() {
        if (autoRefreshTimeline != null) {
            autoRefreshTimeline.stop();
        }
        if (scheduler != null) {
            scheduler.shutdown();
        }
        addLog("🔚 监控界面关闭");
        System.out.println("票务系统监控界面已关闭");
    }

    // 在 TicketCoreUI 中添加测试数据初始化方法
    private void initializeTestData() {
        addLog("🧪 初始化测试数据...");

        try {
            // 添加测试车次
            Train train1 = new Train();
            train1.setTrainId("G101");
            train1.setTrainName("北京南-上海虹桥");
            train1.setFromStation("北京南");
            train1.setToStation("上海虹桥");
            train1.setSeatInventory(new HashMap<>() {{
                put("一等座", 20);
                put("二等座", 100);
            }});
            ticketService.addOrUpdateTrain(train1);

            Train train2 = new Train();
            train2.setTrainId("G202");
            train2.setTrainName("北京西-广州南");
            train2.setFromStation("北京西");
            train2.setToStation("广州南");
            train2.setSeatInventory(new HashMap<>() {{
                put("商务座", 10);
                put("一等座", 30);
                put("二等座", 150);
            }});
            ticketService.addOrUpdateTrain(train2);

            // 添加测试订单
            PurchaseRequest request1 = new PurchaseRequest();
            request1.setTerminalId("APP_001");
            request1.setTrainId("G101");
            request1.setSeatType("二等座");
            request1.setPassengerCount(2);

            Order order1 = orderService.createOrder("APP_001", request1);
            orderService.lockSuccess(order1.getOrderId());

            PurchaseRequest request2 = new PurchaseRequest();
            request2.setTerminalId("KIOSK_001");
            request2.setTrainId("G202");
            request2.setSeatType("一等座");
            request2.setPassengerCount(1);

            Order order2 = orderService.createOrder("KIOSK_001", request2);
            orderService.confirmPayment(order2.getOrderId(), "PAY_001");

            addLog("✅ 测试数据初始化完成");

        } catch (Exception e) {
            addLog("❌ 测试数据初始化失败: " + e.getMessage());
        }
    }

    /**
     * 从Socket适配器获取实时车次数据
     */
    private List<Train> getRealTimeTrains() {
        try {
            // 🔧 修复：使用多种方式获取数据
            List<Train> trains = ticketService.getAllTrains();

            // 🔧 优化：条件输出调试信息
            if (DEBUG_DATA_LOAD) {
                System.out.println("📊 UI获取车次数据: " + (trains != null ? trains.size() : 0) + " 个车次");
            }

            if (trains == null || trains.isEmpty()) {
                if (INFO_MAJOR_EVENTS) {
                    System.out.println("⚠️ UI: 车次数据为空，检查数据流");
                }
                return new ArrayList<>();
            }

            // 🔧 优化：只在调试模式下输出详细车次信息
            if (DEBUG_TRAIN_DETAILS) {
                for (Train train : trains) {
                    System.out.println("🚄 " + train.getTrainId() + " - " +
                            train.getFromStation() + "→" + train.getToStation() +
                            " 余票: " + (train.getSeatInventory() != null ? train.getSeatInventory() : "无库存"));
                }
            }

            return trains;
        } catch (Exception e) {
            // 🔧 优化：错误信息仍然输出
            System.err.println("❌ UI获取车次数据失败: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * 获取实时订单数据
     */
    private List<Order> getRealTimeOrders() {
        try {
            List<Order> allOrders = new ArrayList<>();

            for (OrderStatus status : OrderStatus.values()) {
                List<Order> orders = orderService.getOrdersByStatus(status);
                if (orders != null) {
                    allOrders.addAll(orders);
                }
            }

            // 🔧 优化：条件输出订单信息
            if (DEBUG_DATA_LOAD && allOrders.size() > 0) {
                System.out.println("📦 UI获取订单数据: " + allOrders.size() + " 个订单");
            }

            return allOrders;
        } catch (Exception e) {
            System.err.println("❌ UI获取订单数据失败: " + e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * 在UI中添加数据同步状态显示
     */
    private void addSyncStatusIndicator() {
        // 在createHeader方法中添加同步状态显示
        HBox syncStatusBox = new HBox(10);
        syncStatusBox.setAlignment(Pos.CENTER);

        Label syncLabel = new Label("数据同步:");
        syncLabel.setStyle("-fx-text-fill: white;");

        Label syncValue = new Label("实时");
        syncValue.setStyle("-fx-text-fill: #2ecc71; -fx-font-weight: bold;");
        syncValue.setId("sync-status");

        syncStatusBox.getChildren().addAll(syncLabel, syncValue);

        // 在header的HBox中添加这个syncStatusBox
        // 需要修改createHeader方法，在controlButtons之前添加
    }

    // ==================== 主程序入口 ====================

    public static void main(String[] args) {
        launch(args);
    }
}