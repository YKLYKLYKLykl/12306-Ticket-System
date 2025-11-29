package com.bupt.ticket.terminal.ui;

import com.bupt.ticket.terminal.api.TerminalServiceProxy;
import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.terminal.config.TerminalConfig;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 购票终端用户界面 - JavaFX版本 (12306风格)
 */
public class TerminalFXUI {
    // 🔧 重构：移除直接的服务依赖，通过代理工厂获取
    private TerminalService getTerminalService() {
        return TerminalServiceProxy.getInstance();
    }

    private Stage primaryStage;
    private BorderPane rootLayout;
    private TextArea logTextArea;
    private ObservableList<Train> trainList;
    private ObservableList<Order> orderList;
    private Label statusLabel;
    private DateTimeFormatter timeFormatter;
    private StackPane centerContent;

    private VBox resultBox;

    // 在 TerminalFXUI 类中添加实例变量
    private final Set<String> handledTimeoutOrders = new HashSet<>();
    private final Map<String, Timeline> orderTimelines = new HashMap<>();

    // 🔧 重构：简化构造函数，移除服务参数
    public TerminalFXUI() {
        this.trainList = FXCollections.observableArrayList();
        this.orderList = FXCollections.observableArrayList();
        this.timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    }

    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        this.primaryStage.setTitle("中国铁路购票系统 - 终端版");

        initRootLayout();
        show12306Layout();

        // 🔧 重构：通过代理工厂获取服务实例进行注册
        registerTerminal();
    }

    private void initRootLayout() {
        rootLayout = new BorderPane();
        rootLayout.setPrefSize(1200, 800);

        // 创建顶部状态栏
        createStatusBar();

        // 创建底部日志区域
        createLogArea();

        Scene scene = new Scene(rootLayout);
        // 加载CSS样式
        try {
            scene.getStylesheets().add(getClass().getResource("/styles/terminal.css").toExternalForm());
        } catch (Exception e) {
            System.out.println("无法加载CSS文件，使用默认样式: " + e.getMessage());
        }
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private void createStatusBar() {
        HBox statusBar = new HBox(10);
        statusBar.setPadding(new Insets(10));
        statusBar.setStyle("-fx-background-color: #f8f9fa; -fx-border-color: #dee2e6; -fx-border-width: 0 0 1 0;");

        Label titleLabel = new Label("终端状态");
        titleLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        statusLabel = new Label("正在初始化...");
        statusLabel.setStyle("-fx-text-fill: #666666;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label terminalInfo = new Label(String.format("终端ID: %s | 类型: %s",
                TerminalConfig.getDynamicTerminalId(),  // ✅ 使用动态配置
                TerminalConfig.getDynamicTerminalType().getDescription()));  // ✅ 使用动态配置

        statusBar.getChildren().addAll(titleLabel, statusLabel, spacer, terminalInfo);
        rootLayout.setTop(statusBar);
    }

    private void createLogArea() {
        VBox logContainer = new VBox(5);
        logContainer.setPadding(new Insets(10));

        Label logTitle = new Label("操作日志");
        logTitle.setStyle("-fx-font-weight: bold;");

        logTextArea = new TextArea();
        logTextArea.setEditable(false);
        logTextArea.setPrefHeight(120);
        logTextArea.setStyle("-fx-font-family: 'Monospaced'; -fx-font-size: 12px;");

        logContainer.getChildren().addAll(logTitle, logTextArea);
        rootLayout.setBottom(logContainer);
    }

    private void show12306Layout() {
        // 主容器 - 使用BorderPane模拟12306布局
        BorderPane mainLayout = new BorderPane();
        mainLayout.setStyle("-fx-background-color: #f5f5f5;");

        // 顶部导航栏 - 12306风格
        HBox topNavBar = createTopNavBar();
        mainLayout.setTop(topNavBar);

        // 左侧功能菜单 - 12306风格
        VBox leftMenu = createLeftMenu();
        mainLayout.setLeft(leftMenu);

        // 中央内容区域
        centerContent = new StackPane();
        centerContent.setStyle("-fx-background-color: white; -fx-border-color: #e0e0e0; -fx-border-width: 1;");
        centerContent.getChildren().add(createWelcomePanel());
        mainLayout.setCenter(centerContent);

        rootLayout.setCenter(mainLayout);
    }

    private HBox createTopNavBar() {
        HBox navBar = new HBox(20);
        navBar.setPadding(new Insets(15, 30, 15, 30));
        navBar.setStyle("-fx-background-color: #1e88e5; -fx-background-radius: 0 0 8 8;");
        navBar.setAlignment(Pos.CENTER_LEFT);

        // logo和标题
        HBox logoSection = new HBox(10);
        logoSection.setAlignment(Pos.CENTER_LEFT);

        Label logo = new Label("🚄");
        logo.setStyle("-fx-font-size: 24px;");

        Label title = new Label("中国铁路购票系统");
        title.setStyle("-fx-text-fill: white; -fx-font-size: 20px; -fx-font-weight: bold;");

        logoSection.getChildren().addAll(logo, title);

        // 导航菜单
        HBox navMenu = new HBox(25);
        navMenu.setAlignment(Pos.CENTER_LEFT);

        String[] menuItems = {"车票预订", "订单查询", "退票办理", "系统状态"};
        for (String item : menuItems) {
            Label menuItem = new Label(item);
            menuItem.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-cursor: hand; -fx-padding: 8 12;");
            menuItem.setOnMouseEntered(e -> menuItem.setStyle("-fx-text-fill: #ffd54f; -fx-font-size: 14px; -fx-cursor: hand; -fx-padding: 8 12; -fx-background-color: rgba(255,255,255,0.1); -fx-background-radius: 4;"));
            menuItem.setOnMouseExited(e -> menuItem.setStyle("-fx-text-fill: white; -fx-font-size: 14px; -fx-cursor: hand; -fx-padding: 8 12;"));

            // 设置点击事件
            switch (item) {
                case "车票预订":
                    menuItem.setOnMouseClicked(e -> showPurchaseDialog());
                    break;
                case "订单查询":
                    menuItem.setOnMouseClicked(e -> showOrderQueryDialog());
                    break;
                case "退票办理":
                    menuItem.setOnMouseClicked(e -> showRefundDialog());
                    break;
                case "系统状态":
                    menuItem.setOnMouseClicked(e -> showSystemStatus());
                    break;
            }

            navMenu.getChildren().add(menuItem);
        }

        Region spacer1 = new Region();
        HBox.setHgrow(spacer1, Priority.ALWAYS);

        // 用户信息区域
        HBox userSection = new HBox(10);
        userSection.setAlignment(Pos.CENTER_RIGHT);

        Label userName = new Label("终端用户");
        userName.setStyle("-fx-text-fill: white; -fx-font-size: 14px;");

        Label terminalInfo = new Label("终端ID: " + TerminalConfig.getDynamicTerminalId());
        terminalInfo.setStyle("-fx-text-fill: #e3f2fd; -fx-font-size: 12px;");

        userSection.getChildren().addAll(userName, terminalInfo);

        // 修复：使用不同的spacer实例
        Region spacer2 = new Region();
        HBox.setHgrow(spacer2, Priority.ALWAYS);

        navBar.getChildren().addAll(logoSection, spacer1, navMenu, spacer2, userSection);
        return navBar;
    }

    private VBox createLeftMenu() {
        VBox leftMenu = new VBox();
        leftMenu.setPrefWidth(200);
        leftMenu.setStyle("-fx-background-color: white; -fx-border-color: #e0e0e0; -fx-border-width: 0 1 0 0;");
        leftMenu.setPadding(new Insets(20, 0, 20, 0));

        Label menuTitle = new Label("功能菜单");
        menuTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1e88e5; -fx-padding: 0 0 15 20;");

        VBox menuItems = new VBox(5);

        // 合并后的菜单项
        String[][] menuData = {
                {"🔍", "车票查询预订", "查询和购买车票"},  // 合并功能
                {"📋", "订单管理", "查看和管理订单"},
                {"📊", "系统状态", "查看系统运行情况"},
                {"🚪", "退出系统", "安全退出系统"}
        };

        for (String[] item : menuData) {
            Button menuButton = createMenuButton(item[0], item[1], item[2]);
            menuItems.getChildren().add(menuButton);
        }

        leftMenu.getChildren().addAll(menuTitle, menuItems);
        return leftMenu;
    }

    private Button createMenuButton(String icon, String title, String description) {
        Button button = new Button();
        button.setPrefWidth(180);
        button.setPrefHeight(50);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #666; -fx-font-size: 14px; -fx-cursor: hand;");

        HBox content = new HBox(10);
        content.setAlignment(Pos.CENTER_LEFT);
        content.setPadding(new Insets(0, 0, 0, 15));

        Label iconLabel = new Label(icon);
        iconLabel.setStyle("-fx-font-size: 16px;");

        VBox textContent = new VBox(2);
        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-weight: bold; -fx-text-fill: #333;");

        Label descLabel = new Label(description);
        descLabel.setStyle("-fx-text-fill: #999; -fx-font-size: 11px;");

        textContent.getChildren().addAll(titleLabel, descLabel);
        content.getChildren().addAll(iconLabel, textContent);

        button.setGraphic(content);

        // 悬停效果
        button.setOnMouseEntered(e -> {
            button.setStyle("-fx-background-color: #e3f2fd; -fx-border-color: #1e88e5; -fx-border-width: 0 0 0 3; -fx-text-fill: #1e88e5; -fx-font-size: 14px; -fx-cursor: hand;");
        });

        button.setOnMouseExited(e -> {
            button.setStyle("-fx-background-color: transparent; -fx-border-color: transparent; -fx-text-fill: #666; -fx-font-size: 14px; -fx-cursor: hand;");
        });

        // 设置点击事件
        switch (title) {
            case "车票查询预订":  // 合并的功能
                button.setOnAction(e -> showTicketQueryAndBookPanel());
                break;
            case "订单管理":
                button.setOnAction(e -> queryAllOrdersByUser());
                break;
            case "系统状态":
                button.setOnAction(e -> showSystemStatus());
                break;
            case "退出系统":
                button.setOnAction(e -> exitSystem());
                break;
        }

        return button;
    }

    private VBox createWelcomePanel() {
        VBox welcomePanel = new VBox(20);
        welcomePanel.setPadding(new Insets(40));
        welcomePanel.setAlignment(Pos.CENTER);

        Label welcomeTitle = new Label("欢迎使用中国铁路购票系统");
        welcomeTitle.setStyle("-fx-font-size: 28px; -fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        Label welcomeSubtitle = new Label("安全 · 便捷 · 高效");
        welcomeSubtitle.setStyle("-fx-font-size: 16px; -fx-text-fill: #666;");

        // 功能快捷入口
        GridPane quickAccess = new GridPane();
        quickAccess.setHgap(20);
        quickAccess.setVgap(20);
        quickAccess.setAlignment(Pos.CENTER);

        String[][] quickItems = {
                {"🚄", "车票预订", "快速购票"},
                {"🔍", "余票查询", "实时查询"},
                {"📋", "我的订单", "订单管理"},
                {"💸", "退票改签", "售后服务"}
        };

        for (int i = 0; i < quickItems.length; i++) {
            String[] item = quickItems[i];
            Button quickBtn = createQuickButton(item[0], item[1], item[2]);
            quickAccess.add(quickBtn, i % 2, i / 2);
        }

        welcomePanel.getChildren().addAll(welcomeTitle, welcomeSubtitle, quickAccess);
        return welcomePanel;
    }

    private Button createQuickButton(String icon, String title, String subtitle) {
        Button button = new Button();
        button.setPrefSize(180, 100);
        button.setStyle("-fx-background-color: white; -fx-border-color: #e0e0e0; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");

        VBox content = new VBox(8);
        content.setAlignment(Pos.CENTER);

        Label iconLabel = new Label(icon);
        iconLabel.setStyle("-fx-font-size: 32px;");

        Label titleLabel = new Label(title);
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #333;");

        Label subtitleLabel = new Label(subtitle);
        subtitleLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #999;");

        content.getChildren().addAll(iconLabel, titleLabel, subtitleLabel);
        button.setGraphic(content);

        // 悬停效果
        button.setOnMouseEntered(e -> {
            button.setStyle("-fx-background-color: #e3f2fd; -fx-border-color: #1e88e5; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");
        });

        button.setOnMouseExited(e -> {
            button.setStyle("-fx-background-color: white; -fx-border-color: #e0e0e0; -fx-border-radius: 8; -fx-background-radius: 8; -fx-cursor: hand;");
        });

        // 设置点击事件
        switch (title) {
            case "车票预订":
                button.setOnAction(e -> showPurchaseDialog());
                break;
            case "余票查询":
                button.setOnAction(e -> refreshTrainList());
                break;
            case "我的订单":
                button.setOnAction(e -> showOrderQueryDialog());
                break;
            case "退票改签":
                button.setOnAction(e -> showRefundDialog());
                break;
        }

        return button;
    }

    // ==================== 业务功能方法 ====================

    private void registerTerminal() {
        logMessage("正在注册终端...");

        new Thread(() -> {
            try {
                boolean success = getTerminalService().registerTerminal();
                Platform.runLater(() -> {
                    if (success) {
                        logMessage("✅ 终端注册成功");
                        updateStatus("系统就绪", "green");
                    } else {
                        logMessage("❌ 终端注册失败，请检查网络连接");
                        updateStatus("注册失败", "red");
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 终端注册异常: " + e.getMessage());
                    updateStatus("注册异常", "red");
                });
            }
        }).start();
    }

    private void refreshTrainList() {
        logMessage("正在获取车次信息...");
        updateStatus("获取车次信息中...", "orange");

        new Thread(() -> {
            try {
                List<Train> trains = getTerminalService().refreshTrainList();
                Platform.runLater(() -> {
                    trainList.setAll(trains);
                    if (trains.isEmpty()) {
                        logMessage("⚠️ 未找到可用车次");
                        showAlert(Alert.AlertType.WARNING, "提示", "未找到可用车次");
                    } else {
                        logMessage("✅ 成功获取 " + trains.size() + " 个车次信息");
                        showTrainListPanel();
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 获取车次信息失败: " + e.getMessage());
                    updateStatus("获取失败", "red");
                    showAlert(Alert.AlertType.ERROR, "错误", "获取车次信息失败: " + e.getMessage());
                });
            }
        }).start();
    }

// ==================== 修改车次查询界面 - 按日期分组显示 ====================

    private void showTrainListPanel() {
        VBox trainPanel = new VBox(15);
        trainPanel.setPadding(new Insets(20));
        trainPanel.setStyle("-fx-background-color: white;");

        // 顶部标题和刷新按钮
        HBox headerBox = new HBox(10);
        headerBox.setAlignment(Pos.CENTER_LEFT);

        Label titleLabel = new Label("车次查询与预订");
        titleLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        Button refreshBtn = new Button("刷新列表");
        refreshBtn.setStyle("-fx-background-color: #4caf50; -fx-text-fill: white;");
        refreshBtn.setOnAction(e -> refreshTrainList());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        headerBox.getChildren().addAll(titleLabel, spacer, refreshBtn);

        // 按日期分组的车次列表
        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setStyle("-fx-background: white; -fx-border-color: #e0e0e0;");

        VBox trainsContainer = new VBox(10);
        trainsContainer.setPadding(new Insets(15));

        // 按日期分组显示车次
        Map<String, List<Train>> trainsByDate = groupTrainsByDate(trainList);

        if (trainsByDate.isEmpty()) {
            Label noTrainsLabel = new Label("暂无可用车次");
            noTrainsLabel.setStyle("-fx-font-size: 16px; -fx-text-fill: #666; -fx-alignment: center;");
            trainsContainer.getChildren().add(noTrainsLabel);
        } else {
            for (Map.Entry<String, List<Train>> entry : trainsByDate.entrySet()) {
                VBox dateGroup = createDateTrainGroup(entry.getKey(), entry.getValue());
                trainsContainer.getChildren().add(dateGroup);
            }
        }

        scrollPane.setContent(trainsContainer);

        Button backBtn = new Button("返回首页");
        backBtn.setStyle("-fx-background-color: #757575; -fx-text-fill: white;");
        backBtn.setOnAction(e -> centerContent.getChildren().setAll(createWelcomePanel()));

        trainPanel.getChildren().addAll(headerBox, scrollPane, backBtn);
        centerContent.getChildren().setAll(trainPanel);
    }

    // ==================== 创建合并的车票查询预定界面 ====================

    /**
     * 显示车票查询与预定界面（合并功能）- 修复版本
     */
    private void showTicketQueryAndBookPanel() {
        VBox mainPanel = new VBox(15);
        mainPanel.setPadding(new Insets(20));
        mainPanel.setStyle("-fx-background-color: white;");

        // 顶部标题
        Label titleLabel = new Label("车票查询与预订");
        titleLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        // 查询条件区域
        VBox queryBox = createQueryConditionBox();

        // 车次列表区域 - 修复：正确初始化 resultBox
        resultBox = createTrainResultBox();

        mainPanel.getChildren().addAll(titleLabel, queryBox, resultBox);
        centerContent.getChildren().setAll(mainPanel);

        // 新增：界面初始化时自动加载当日车次信息
        autoLoadTodayTrains();
    }


    /**
     * 自动加载当日车次信息
     */
    private void autoLoadTodayTrains() {
        logMessage("正在自动加载当日车次信息...");
        updateStatus("加载车次信息中...", "orange");

        new Thread(() -> {
            try {
                // 获取当日日期
                String today = java.time.LocalDate.now().toString();

                // 调用服务层方法获取当日车次
                List<Train> trains = getTerminalService().queryTrainsByDate(today);

                Platform.runLater(() -> {
                    // 安全地更新表格
                    updateTrainTableView(trains);

                    if (trains.isEmpty()) {
                        logMessage("⚠️ 今日暂无可用车次");
                    } else {
                        logMessage("✅ 成功加载 " + trains.size() + " 个当日车次信息");
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 自动加载车次信息失败: " + e.getMessage());
                    updateStatus("加载失败", "red");
                    showAlert(Alert.AlertType.WARNING, "提示", "自动加载车次信息失败，请手动查询");
                });
            }
        }).start();
    }

    /**
     * 创建查询条件区域
     */
    private VBox createQueryConditionBox() {
        VBox queryBox = new VBox(10);
        queryBox.setStyle("-fx-background-color: #f8f9fa; -fx-border-color: #dee2e6; -fx-border-radius: 8; -fx-padding: 15;");

        Label queryTitle = new Label("查询条件");
        queryTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #333;");

        HBox conditionBox = new HBox(15);
        conditionBox.setAlignment(Pos.CENTER_LEFT);

        // 乘车日期选择
        VBox dateBox = new VBox(5);
        Label dateLabel = new Label("乘车日期:");
        DatePicker travelDatePicker = new DatePicker();
        travelDatePicker.setValue(LocalDate.now());
        travelDatePicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date.compareTo(LocalDate.now()) < 0);
            }
        });
        dateBox.getChildren().addAll(dateLabel, travelDatePicker);

        // 出发站
        VBox fromBox = new VBox(5);
        Label fromLabel = new Label("出发站:");
        TextField fromField = new TextField();
        fromField.setPromptText("例如: 北京");
        fromField.setPrefWidth(120);
        fromBox.getChildren().addAll(fromLabel, fromField);

        // 到达站
        VBox toBox = new VBox(5);
        Label toLabel = new Label("到达站:");
        TextField toField = new TextField();
        toField.setPromptText("例如: 上海");
        toField.setPrefWidth(120);
        toBox.getChildren().addAll(toLabel, toField);

        // 查询按钮
        Button queryBtn = new Button("查询车次");
        queryBtn.setStyle("-fx-background-color: #1e88e5; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 20;");
        queryBtn.setOnAction(e -> {
            String travelDate = travelDatePicker.getValue().toString();
            String fromStation = fromField.getText().trim();
            String toStation = toField.getText().trim();
            queryTrainsByConditions(travelDate, fromStation, toStation);
        });

        conditionBox.getChildren().addAll(dateBox, fromBox, toBox, queryBtn);
        queryBox.getChildren().addAll(queryTitle, conditionBox);

        return queryBox;
    }

    /**
     * 创建车次结果显示区域 - 修复版本
     */
    private VBox createTrainResultBox() {
        VBox resultBox = new VBox(10);

        Label resultTitle = new Label("查询结果");
        resultTitle.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #333;");

        // 结果表格
        TableView<Train> tableView = new TableView<>();
        tableView.setPrefHeight(400);

        // 绑定数据到表格
        tableView.setItems(FXCollections.observableArrayList());

        // 创建表格列（保持原有代码不变）
        TableColumn<Train, String> trainIdCol = new TableColumn<>("车次");
        trainIdCol.setCellValueFactory(new PropertyValueFactory<>("trainId"));
        trainIdCol.setPrefWidth(100);

        TableColumn<Train, String> trainNameCol = new TableColumn<>("车次名称");
        trainNameCol.setCellValueFactory(new PropertyValueFactory<>("trainName"));
        trainNameCol.setPrefWidth(120);

        TableColumn<Train, String> fromStationCol = new TableColumn<>("出发站");
        fromStationCol.setCellValueFactory(new PropertyValueFactory<>("fromStation"));
        fromStationCol.setPrefWidth(100);

        TableColumn<Train, String> toStationCol = new TableColumn<>("到达站");
        toStationCol.setCellValueFactory(new PropertyValueFactory<>("toStation"));
        toStationCol.setPrefWidth(100);

        TableColumn<Train, String> timeCol = new TableColumn<>("发车-到达");
        timeCol.setCellValueFactory(cellData ->
                new SimpleStringProperty(cellData.getValue().getDepartureTime() + " - " + cellData.getValue().getArrivalTime()));
        timeCol.setPrefWidth(120);

        TableColumn<Train, String> seatsCol = new TableColumn<>("席位余票");
        seatsCol.setPrefWidth(150);
        seatsCol.setCellFactory(col -> new TableCell<Train, String>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setText(null);
                    setGraphic(null);
                } else {
                    Train train = getTableView().getItems().get(getIndex());
                    VBox seatsBox = new VBox(2);
                    for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
                        if (entry.getValue() > 0) {
                            HBox seatItem = new HBox(5);
                            Label typeLabel = new Label(entry.getKey());
                            typeLabel.setStyle("-fx-font-size: 10px;");
                            Label countLabel = new Label(entry.getValue() + "张");
                            countLabel.setStyle("-fx-text-fill: #4caf50; -fx-font-size: 10px; -fx-font-weight: bold;");
                            seatItem.getChildren().addAll(typeLabel, countLabel);
                            seatsBox.getChildren().add(seatItem);
                        }
                    }
                    setGraphic(seatsBox);
                }
            }
        });

        TableColumn<Train, Double> priceCol = new TableColumn<>("票价");
        priceCol.setCellValueFactory(new PropertyValueFactory<>("basePrice"));
        priceCol.setPrefWidth(80);
        priceCol.setCellFactory(col -> new TableCell<Train, Double>() {
            @Override
            protected void updateItem(Double price, boolean empty) {
                super.updateItem(price, empty);
                if (empty || price == null) {
                    setText(null);
                } else {
                    setText("¥" + String.format("%.0f", price));
                    setStyle("-fx-text-fill: #ff9800; -fx-font-weight: bold;");
                }
            }
        });

        TableColumn<Train, Void> actionCol = new TableColumn<>("操作");
        actionCol.setPrefWidth(100);
        actionCol.setCellFactory(col -> new TableCell<Train, Void>() {
            private final Button bookButton = new Button("预订");

            {
                bookButton.setStyle("-fx-background-color: #ff9800; -fx-text-fill: white; -fx-font-size: 12px;");
                bookButton.setOnAction(e -> {
                    Train train = getTableView().getItems().get(getIndex());
                    showQuickBookDialog(train);
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    setGraphic(bookButton);
                }
            }
        });

        tableView.getColumns().addAll(trainIdCol, trainNameCol, fromStationCol, toStationCol,
                timeCol, seatsCol, priceCol, actionCol);

        resultBox.getChildren().addAll(resultTitle, tableView);
        return resultBox;
    }

    /**
     * 按条件查询车次 - 修复版本
     */
    private void queryTrainsByConditions(String travelDate, String fromStation, String toStation) {
        logMessage("正在查询车次 - 日期:" + travelDate + " 出发:" + fromStation + " 到达:" + toStation);
        updateStatus("查询车次中...", "orange");

        new Thread(() -> {
            try {
                List<Train> trains = getTerminalService().queryTrainsByDate(travelDate);

                // 调试信息
                debugTrainData(trains);

                // 客户端过滤出发站和到达站
                List<Train> filteredTrains = trains.stream()
                        .filter(train -> fromStation.isEmpty() ||
                                (train.getFromStation() != null && train.getFromStation().contains(fromStation)))
                        .filter(train -> toStation.isEmpty() ||
                                (train.getToStation() != null && train.getToStation().contains(toStation)))
                        .collect(java.util.stream.Collectors.toList());

                Platform.runLater(() -> {
                    // 安全地更新表格
                    updateTrainTableView(filteredTrains);

                    if (filteredTrains.isEmpty()) {
                        logMessage("⚠️ 未找到符合条件的车次");
                        showAlert(Alert.AlertType.INFORMATION, "查询结果", "未找到符合条件的车次");
                    } else {
                        logMessage("✅ 找到 " + filteredTrains.size() + " 个符合条件的车次");
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 查询车次失败: " + e.getMessage());
                    updateStatus("查询失败", "red");
                    showAlert(Alert.AlertType.ERROR, "错误", "查询车次失败: " + e.getMessage());
                });
            }
        }).start();
    }
    /**
     * 更新表格数据 - 修复版本
     */
    private void updateTrainTableView(List<Train> trains) {
        if (resultBox != null && resultBox.getChildren().size() > 1) {
            javafx.scene.Node node = resultBox.getChildren().get(1);
            if (node instanceof TableView) {
                @SuppressWarnings("unchecked")
                TableView<Train> tableView = (TableView<Train>) node;
                tableView.setItems(FXCollections.observableArrayList(trains));

                // 添加调试信息
                System.out.println("✅ 成功更新表格数据，车次数量: " + trains.size());
                logMessage("✅ 成功更新表格数据，车次数量: " + trains.size());
            } else {
                System.out.println("❌ 第二个子节点不是TableView，实际类型: " + node.getClass().getSimpleName());
            }
        } else {
            System.out.println("❌ resultBox 未正确初始化或子节点数量不足");
            logMessage("❌ 界面组件初始化异常，请重新打开查询页面");
        }
    }

    /**
     * 快速预订对话框
     */
    private void showQuickBookDialog(Train train) {
        Dialog<PurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle("车票预订");
        dialog.setHeaderText("购买 " + train.getTrainId() + " 次列车");
        dialog.initOwner(primaryStage);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 150, 10, 10));

        // 车次信息
        Label trainInfo = new Label(String.format("%s %s → %s",
                train.getTrainId(), train.getFromStation(), train.getToStation()));
        trainInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        Label timeInfo = new Label(String.format("发车: %s 到达: %s",
                train.getDepartureTime(), train.getArrivalTime()));
        timeInfo.setStyle("-fx-text-fill: #666;");

        // 席位类型选择
        ComboBox<String> seatTypeCombo = new ComboBox<>();
        for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
            if (entry.getValue() > 0) {
                seatTypeCombo.getItems().add(entry.getKey() + " (" + entry.getValue() + "张)");
            }
        }
        if (!seatTypeCombo.getItems().isEmpty()) {
            seatTypeCombo.setValue(seatTypeCombo.getItems().get(0));
        }

        // 购票人数
        Spinner<Integer> passengerSpinner = new Spinner<>(1, 5, 1);

        grid.add(new Label("车次信息:"), 0, 0);
        grid.add(trainInfo, 1, 0, 2, 1);
        grid.add(new Label("时间信息:"), 0, 1);
        grid.add(timeInfo, 1, 1, 2, 1);
        grid.add(new Label("席位类型:"), 0, 2);
        grid.add(seatTypeCombo, 1, 2);
        grid.add(new Label("购票人数:"), 0, 3);
        grid.add(passengerSpinner, 1, 3);

        dialog.getDialogPane().setContent(grid);

        ButtonType purchaseButtonType = new ButtonType("立即购买", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(purchaseButtonType, ButtonType.CANCEL);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == purchaseButtonType) {
                String selectedSeat = seatTypeCombo.getValue().split(" ")[0];
                PurchaseRequest request = new PurchaseRequest();
                request.setTerminalId(TerminalConfig.TERMINAL_ID);
                request.setTrainId(train.getTrainId());

                // 🔧 修复：提供默认乘车日期
                String travelDate = train.getTravelDate();
                if (travelDate == null || travelDate.trim().isEmpty()) {
                    // 使用当前日期作为默认值
                    travelDate = java.time.LocalDate.now().toString();
                    System.out.println("⚠️ 车次缺少乘车日期，使用默认日期: " + travelDate);
                }

                request.setTravelDate(travelDate);
                request.setSeatType(selectedSeat);
                request.setPassengerCount(passengerSpinner.getValue());

                // 🔍 添加调试信息
                System.out.println("🔍 购票请求详情:");
                System.out.println("  - 车次: " + request.getTrainId());
                System.out.println("  - 乘车日期: " + request.getTravelDate());
                System.out.println("  - 席位: " + request.getSeatType());
                System.out.println("  - 人数: " + request.getPassengerCount());
                System.out.println("  - 验证结果: " + request.isValid());
                if (!request.isValid()) {
                    System.out.println("  - 验证错误: " + request.getValidationError());
                }

                return request;
            }
            return null;
        });

        Optional<PurchaseRequest> result = dialog.showAndWait();
        result.ifPresent(this::processPurchase);
    }


    /**
     * 按乘车日期分组车次
     */
    private Map<String, List<Train>> groupTrainsByDate(List<Train> trains) {
        Map<String, List<Train>> grouped = new HashMap<>();

        // 模拟数据：为每个车次分配一个乘车日期
        // 实际项目中，Train 类应该包含 travelDate 字段
        LocalDate today = LocalDate.now();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");

        for (int i = 0; i < trains.size(); i++) {
            Train train = trains.get(i);
            String travelDate = today.plusDays(i % 3).format(formatter); // 模拟不同日期

            grouped.computeIfAbsent(travelDate, k -> new ArrayList<>()).add(train);
        }

        return grouped;
    }

    /**
     * 创建日期分组的车次显示
     */
    private VBox createDateTrainGroup(String travelDate, List<Train> trains) {
        VBox dateGroup = new VBox(10);
        dateGroup.setStyle("-fx-background-color: #f8f9fa; -fx-border-color: #dee2e6; -fx-border-radius: 8; -fx-padding: 15;");

        // 日期标题
        Label dateLabel = new Label("乘车日期: " + formatTravelDate(travelDate));
        dateLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        VBox trainsList = new VBox(8);

        for (Train train : trains) {
            HBox trainItem = createTrainItem(train, travelDate);
            trainsList.getChildren().add(trainItem);
        }

        dateGroup.getChildren().addAll(dateLabel, trainsList);
        return dateGroup;
    }

    /**
     * 格式化乘车日期
     */
    private String formatTravelDate(String travelDate) {
        try {
            LocalDate date = LocalDate.parse(travelDate);
            return date.format(DateTimeFormatter.ofPattern("yyyy年MM月dd日 E"));
        } catch (Exception e) {
            return travelDate;
        }
    }

    /**
     * 创建单个车次显示项
     */
    private HBox createTrainItem(Train train, String travelDate) {
        HBox trainItem = new HBox(15);
        trainItem.setStyle("-fx-background-color: white; -fx-border-color: #e0e0e0; -fx-border-radius: 6; -fx-padding: 15;");
        trainItem.setAlignment(Pos.CENTER_LEFT);

        // 车次基本信息
        VBox trainInfo = new VBox(5);
        trainInfo.setPrefWidth(300);

        Label trainIdLabel = new Label(train.getTrainId() + " " + train.getTrainName());
        trainIdLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold; -fx-text-fill: #333;");

        Label routeLabel = new Label(train.getFromStation() + " → " + train.getToStation());
        routeLabel.setStyle("-fx-text-fill: #666;");

        Label timeLabel = new Label(train.getDepartureTime() + " - " + train.getArrivalTime());
        timeLabel.setStyle("-fx-text-fill: #666; -fx-font-size: 12px;");

        trainInfo.getChildren().addAll(trainIdLabel, routeLabel, timeLabel);

        // 席位信息
        VBox seatInfo = new VBox(5);
        seatInfo.setPrefWidth(200);

        for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
            if (entry.getValue() > 0) {
                HBox seatItem = new HBox(10);
                seatItem.setAlignment(Pos.CENTER_LEFT);

                Label seatTypeLabel = new Label(entry.getKey());
                seatTypeLabel.setStyle("-fx-text-fill: #333;");

                Label seatCountLabel = new Label(entry.getValue() + "张");
                seatCountLabel.setStyle("-fx-text-fill: #4caf50; -fx-font-weight: bold;");

                Label priceLabel = new Label("¥" + String.format("%.0f", train.getBasePrice()));
                priceLabel.setStyle("-fx-text-fill: #ff9800;");

                seatItem.getChildren().addAll(seatTypeLabel, seatCountLabel, priceLabel);
                seatInfo.getChildren().add(seatItem);
            }
        }

        // 预订按钮
        Button bookBtn = new Button("立即预订");
        bookBtn.setStyle("-fx-background-color: #ff9800; -fx-text-fill: white; -fx-font-weight: bold; -fx-padding: 8 16;");
        bookBtn.setOnAction(e -> showQuickPurchaseDialog(train, travelDate));

        trainItem.getChildren().addAll(trainInfo, seatInfo, bookBtn);
        return trainItem;
    }

    /**
     * 快速购票对话框（带乘车日期）
     */
    private void showQuickPurchaseDialog(Train train, String travelDate) {
        Dialog<PurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle("快速购票");
        dialog.setHeaderText("购买 " + train.getTrainId() + " 次列车");
        dialog.initOwner(primaryStage);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 150, 10, 10));

        Label trainInfo = new Label(String.format("%s %s → %s %s发车",
                train.getTrainId(), train.getFromStation(), train.getToStation(), train.getDepartureTime()));
        trainInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        Label dateInfo = new Label("乘车日期: " + formatTravelDate(travelDate));
        dateInfo.setStyle("-fx-text-fill: #666;");

        ComboBox<String> seatTypeCombo = new ComboBox<>();
        // 只显示有余票的席位类型
        for (Map.Entry<String, Integer> entry : train.getSeatInventory().entrySet()) {
            if (entry.getValue() > 0) {
                seatTypeCombo.getItems().add(entry.getKey());
            }
        }
        if (!seatTypeCombo.getItems().isEmpty()) {
            seatTypeCombo.setValue(seatTypeCombo.getItems().get(0));
        }

        Spinner<Integer> passengerSpinner = new Spinner<>(1, 5, 1);

        grid.add(new Label("车次信息:"), 0, 0);
        grid.add(trainInfo, 1, 0, 2, 1);
        grid.add(new Label("乘车日期:"), 0, 1);
        grid.add(dateInfo, 1, 1, 2, 1);
        grid.add(new Label("席位类型:"), 0, 2);
        grid.add(seatTypeCombo, 1, 2);
        grid.add(new Label("购票人数:"), 0, 3);
        grid.add(passengerSpinner, 1, 3);

        dialog.getDialogPane().setContent(grid);

        ButtonType purchaseButtonType = new ButtonType("立即购买", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(purchaseButtonType, ButtonType.CANCEL);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == purchaseButtonType) {
                PurchaseRequest request = new PurchaseRequest();
                request.setTerminalId(TerminalConfig.TERMINAL_ID);
                request.setTrainId(train.getTrainId());
                request.setTravelDate(travelDate);
                request.setSeatType(seatTypeCombo.getValue());
                request.setPassengerCount(passengerSpinner.getValue());
                return request;
            }
            return null;
        });

        Optional<PurchaseRequest> result = dialog.showAndWait();
        result.ifPresent(this::processPurchase);
    }


    private void showPurchaseDialog() {
        Dialog<PurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle("车票预订");
        dialog.setHeaderText("请输入购票信息");
        dialog.initOwner(primaryStage);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 150, 10, 10));

        TextField trainIdField = new TextField();
        trainIdField.setPromptText("例如: G123");

        // 添加乘车日期选择
        DatePicker travelDatePicker = new DatePicker();
        travelDatePicker.setValue(java.time.LocalDate.now());
        travelDatePicker.setDayCellFactory(picker -> new DateCell() {
            @Override
            public void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setDisable(empty || date.compareTo(LocalDate.now()) < 0);
            }
        });

        ComboBox<String> seatTypeCombo = new ComboBox<>();
        seatTypeCombo.getItems().addAll("二等座", "一等座", "商务座", "硬座", "软卧");
        seatTypeCombo.setValue("二等座");

        Spinner<Integer> passengerSpinner = new Spinner<>(1, 5, 1);

        grid.add(new Label("车次号:"), 0, 0);
        grid.add(trainIdField, 1, 0);
        grid.add(new Label("乘车日期:"), 0, 1);
        grid.add(travelDatePicker, 1, 1);
        grid.add(new Label("席位类型:"), 0, 2);
        grid.add(seatTypeCombo, 1, 2);
        grid.add(new Label("购票人数:"), 0, 3);
        grid.add(passengerSpinner, 1, 3);

        dialog.getDialogPane().setContent(grid);

        ButtonType purchaseButtonType = new ButtonType("购买", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(purchaseButtonType, ButtonType.CANCEL);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == purchaseButtonType) {
                PurchaseRequest request = new PurchaseRequest();
                request.setTerminalId(TerminalConfig.TERMINAL_ID);
                request.setTrainId(trainIdField.getText().trim());
                request.setTravelDate(travelDatePicker.getValue().toString());
                request.setSeatType(seatTypeCombo.getValue());
                request.setPassengerCount(passengerSpinner.getValue());
                return request;
            }
            return null;
        });

        Optional<PurchaseRequest> result = dialog.showAndWait();
        result.ifPresent(this::processPurchase);
    }

    private void processPurchase(PurchaseRequest request) {
        if (!request.isValid()) {
            showAlert(Alert.AlertType.ERROR, "错误", "参数错误: " + request.getValidationError());
            return;
        }

        logMessage("✅ 请求参数验证通过，正在锁票...");
        updateStatus("锁票中...", "orange");

        new Thread(() -> {
            LockResult result = getTerminalService().lockTickets(request);
            Platform.runLater(() -> {
                System.out.println("🔍 锁票结果: " + result.isSuccess() + ", 订单号: " + result.getOrderId());

                if (result.isSuccess()) {
                    logMessage("✅ 锁票成功! 订单号: " + result.getOrderId());
                    System.out.println("🎯 准备显示支付确认对话框");

                    // 确保在JavaFX线程中调用
                    try {
                        showPaymentConfirmation(result);
                        System.out.println("✅ 支付确认对话框已显示");
                    } catch (Exception e) {
                        System.err.println("❌ 显示支付确认对话框异常: " + e.getMessage());
                        e.printStackTrace();
                        // 如果对话框显示失败，直接进行支付
                        processImmediatePayment(result.getOrderId());
                    }
                } else {
                    logMessage("❌ 锁票失败: " + result.getMessage());
                    updateStatus("锁票失败", "red");
                    showAlert(Alert.AlertType.ERROR, "锁票失败", result.getMessage());
                }
            });
        }).start();
    }

    /**
     * 显示支付确认对话框 - 修复版本
     */
    private void showPaymentConfirmation(LockResult result) {
        final String orderId = result.getOrderId(); // 创建final变量
        final int lockDuration = result.getLockDuration(); // 创建final变量

        // 使用数组来包装需要修改的变量
        final Timeline[] timelineHolder = new Timeline[1];

        try {
            // 创建自定义对话框
            Dialog<Void> dialog = new Dialog<>();
            dialog.setTitle("支付确认");
            dialog.setHeaderText("锁票成功!");
            dialog.initOwner(primaryStage);

            // 创建倒计时标签
            Label countdownLabel = new Label();
            countdownLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold; -fx-text-fill: #ff9800;");

            VBox content = new VBox(10);
            content.setPadding(new Insets(20));
            content.getChildren().addAll(
                    new Label(String.format("订单号: %s", orderId)),
                    new Label(String.format("锁票成功，请在 %d 秒内完成支付", lockDuration)),
                    countdownLabel,
                    new Label("请选择操作:")
            );

            dialog.getDialogPane().setContent(content);

            // 添加按钮
            ButtonType payNowButton = new ButtonType("立即支付", ButtonBar.ButtonData.OK_DONE);
            ButtonType payLaterButton = new ButtonType("稍后支付", ButtonBar.ButtonData.NO);
            ButtonType cancelButton = new ButtonType("取消订单", ButtonBar.ButtonData.CANCEL_CLOSE);

            dialog.getDialogPane().getButtonTypes().addAll(payNowButton, payLaterButton, cancelButton);

            // 倒计时处理 - 修复重复弹窗问题
            final int[] remainingTime = {lockDuration};
            Timeline timeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
                remainingTime[0]--;
                countdownLabel.setText(String.format("剩余支付时间: %d 秒", remainingTime[0]));

                if (remainingTime[0] <= 0) {
                    // 时间到，自动关闭对话框
                    if (timelineHolder[0] != null) {
                        timelineHolder[0].stop();
                    }
                    orderTimelines.remove(orderId);
                    dialog.close();

                    // 检查是否已经处理过这个订单的超时
                    if (!handledTimeoutOrders.contains(orderId)) {
                        handledTimeoutOrders.add(orderId);
                        logMessage("⏰ 支付时间已到，订单自动取消");
                        showOrderTimeoutAlert(orderId);
                    }
                }
            }));
            timeline.setCycleCount(Timeline.INDEFINITE);
            timeline.play();

            // 保存定时器引用
            timelineHolder[0] = timeline;
            orderTimelines.put(orderId, timeline);

            // 设置默认按钮（关闭窗口时的行为）
            dialog.setOnCloseRequest(e -> {
                // 用户直接关闭窗口，不取消订单，保持待支付状态
                logMessage("⏳ 用户关闭支付窗口，订单保持待支付状态");
                // 清理定时器
                if (timelineHolder[0] != null) {
                    timelineHolder[0].stop();
                }
                orderTimelines.remove(orderId);
            });

            // 设置结果处理
            Button payNowBtn = (Button) dialog.getDialogPane().lookupButton(payNowButton);
            payNowBtn.setOnAction(e -> {
                if (timelineHolder[0] != null) {
                    timelineHolder[0].stop();
                }
                orderTimelines.remove(orderId);
                dialog.close();
                processImmediatePayment(orderId);
            });

            Button payLaterBtn = (Button) dialog.getDialogPane().lookupButton(payLaterButton);
            payLaterBtn.setOnAction(e -> {
                if (timelineHolder[0] != null) {
                    timelineHolder[0].stop();
                }
                orderTimelines.remove(orderId);
                dialog.close();
                logMessage("⏳ 用户选择稍后支付，订单保持待支付状态");
                showAlert(Alert.AlertType.INFORMATION, "提示",
                        "订单已保留，您可以在\"订单查询\"中继续支付。剩余时间: " + remainingTime[0] + "秒");
            });

            Button cancelBtn = (Button) dialog.getDialogPane().lookupButton(cancelButton);
            cancelBtn.setOnAction(e -> {
                if (timelineHolder[0] != null) {
                    timelineHolder[0].stop();
                }
                orderTimelines.remove(orderId);
                dialog.close();
                logMessage("❌ 用户取消订单");
                cancelOrder(orderId);
            });

            // 显示对话框
            dialog.showAndWait();

        } catch (Exception e) {
            // 在异常情况下也要确保清理定时器
            if (timelineHolder[0] != null) {
                timelineHolder[0].stop();
            }
            orderTimelines.remove(orderId);

            logMessage("❌ 显示支付确认对话框失败: " + e.getMessage());
            e.printStackTrace();
            // 如果对话框显示失败，直接进行支付
            processImmediatePayment(orderId);
        }
    }

    // 添加专门的订单超时提示方法
    private void showOrderTimeoutAlert(String orderId) {
        Platform.runLater(() -> {
            // 检查是否已经显示过这个订单的超时提示
            if (handledTimeoutOrders.contains(orderId)) {
                Alert alert = new Alert(Alert.AlertType.WARNING);
                alert.setTitle("订单超时");
                alert.setHeaderText("订单支付超时");
                alert.setContentText(String.format("订单号: %s\n\n支付时间已到，订单已自动取消。", orderId));
                alert.initOwner(primaryStage);

                // 设置对话框关闭时的处理
                alert.setOnHidden(e -> {
                    // 从已处理集合中移除，允许后续查询时再次提示
                    handledTimeoutOrders.remove(orderId);
                    // 刷新订单列表以更新状态
                    refreshOrderListIfNeeded();
                });

                alert.showAndWait();
            }
        });
    }

    // 添加清理方法，在适当的时候调用（比如订单支付成功或取消后）
    private void cleanupOrderState(String orderId) {
        handledTimeoutOrders.remove(orderId);
        Timeline timeline = orderTimelines.remove(orderId);
        if (timeline != null) {
            timeline.stop();
        }
    }

    /**
     * 处理立即支付（在预定页面）
     */
    private void processImmediatePayment(String orderId) {
        logMessage("💳 处理立即支付，订单号: " + orderId);
        updateStatus("支付处理中...", "orange");

        new Thread(() -> {
            try {
                // 首先检查订单状态
                Order currentOrder = getTerminalService().queryOrderStatus(orderId);
                if (currentOrder == null) {
                    Platform.runLater(() -> {
                        logMessage("❌ 订单不存在: " + orderId);
                        showAlert(Alert.AlertType.ERROR, "支付失败", "订单不存在");
                        updateStatus("支付失败", "red");
                    });
                    return;
                }

                logMessage("🔍 支付前订单状态: " + currentOrder.getStatusDescription());

                if (currentOrder.getStatus() != OrderStatus.PENDING_PAYMENT) {
                    Platform.runLater(() -> {
                        logMessage("❌ 订单状态已变更，无法支付: " + currentOrder.getStatusDescription());
                        showAlert(Alert.AlertType.WARNING, "支付失败",
                                "订单状态已变更为: " + currentOrder.getStatusDescription() + "，无法立即支付");
                        updateStatus("支付失败", "red");
                    });
                    return;
                }

                // 检查是否已超时
                if (currentOrder.isLockExpired()) {
                    Platform.runLater(() -> {
                        logMessage("❌ 订单已超时，无法支付");
                        showAlert(Alert.AlertType.WARNING, "支付失败", "订单已超过支付时间，无法支付");
                        updateStatus("支付失败", "red");
                    });
                    return;
                }

                // 执行支付
                logMessage("💳 调用支付服务...");
                boolean paymentResult = getTerminalService().confirmPurchase(orderId);
                logMessage("💰 支付服务返回结果: " + paymentResult);

                // 支付后再次查询订单状态确认
                Thread.sleep(800); // 等待状态更新
                Order updatedOrder = getTerminalService().queryOrderStatus(orderId);

                Platform.runLater(() -> {
                    if (paymentResult && updatedOrder != null && updatedOrder.getStatus() == OrderStatus.PAID) {
                        logMessage("✅ 支付成功! 订单号: " + orderId);
                        updateStatus("购票成功", "green");
                        showImmediatePaymentSuccess(orderId);

                        // 刷新订单列表以显示最新状态
                        refreshOrderListIfNeeded();
                    } else {
                        logMessage("❌ 支付失败，订单号: " + orderId);
                        updateStatus("支付失败", "red");

                        String errorMessage = "支付处理失败";
                        if (updatedOrder != null) {
                            errorMessage += "，当前状态: " + updatedOrder.getStatusDescription();
                        } else {
                            errorMessage += "，无法获取订单状态";
                        }
                        showAlert(Alert.AlertType.ERROR, "支付失败", errorMessage);
                    }
                });
            } catch (Exception e) {
                logMessage("❌ 支付处理异常: " + e.getMessage());
                e.printStackTrace();
                Platform.runLater(() -> {
                    updateStatus("支付异常", "red");
                    showAlert(Alert.AlertType.ERROR, "支付失败", "支付处理异常: " + e.getMessage());
                });
            }
        }).start();
    }


    /**
     * 如果需要的话刷新订单列表
     */
    private void refreshOrderListIfNeeded() {
        // 如果当前正在显示订单列表，则刷新它
        if (centerContent.getChildren().size() > 0) {
            javafx.scene.Node currentContent = centerContent.getChildren().get(0);
            if (currentContent instanceof VBox) {
                VBox vbox = (VBox) currentContent;
                if (vbox.getChildren().size() > 0 &&
                        vbox.getChildren().get(0) instanceof Label) {
                    Label titleLabel = (Label) vbox.getChildren().get(0);
                    if (titleLabel.getText().contains("我的订单")) {
                        queryAllOrdersByUser();
                    }
                }
            }
        }
    }

    /**
     * 显示立即支付成功对话框（在预定页面）
     */
    private void showImmediatePaymentSuccess(String orderId) {
        cleanupOrderState(orderId);
        try {
            Order order = getTerminalService().queryOrderStatus(orderId);
            if (order != null && order.getStatus() == OrderStatus.PAID) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("购票成功");
                alert.setHeaderText("恭喜您购票成功!");

                String successMessage = String.format(
                        "✅ 购票成功！\n\n" +
                                "订单号: %s\n" +
                                "车次: %s\n" +
                                "席位: %s\n" +
                                "人数: %d\n" +
                                "金额: ¥%.2f\n" +
                                "状态: %s\n\n" +
                                "祝您旅途愉快！🚄",
                        order.getOrderId(),
                        order.getRequest().getTrainId(),
                        order.getRequest().getSeatType(),
                        order.getRequest().getPassengerCount(),
                        order.getTotalAmount(),
                        order.getStatusDescription()
                );

                alert.setContentText(successMessage);
                alert.initOwner(primaryStage);

                // 添加确认按钮
                ButtonType viewOrdersButton = new ButtonType("查看订单", ButtonBar.ButtonData.OK_DONE);
                ButtonType continueButton = new ButtonType("继续购票", ButtonBar.ButtonData.CANCEL_CLOSE);
                alert.getButtonTypes().setAll(viewOrdersButton, continueButton);

                Optional<ButtonType> result = alert.showAndWait();
                if (result.isPresent() && result.get() == viewOrdersButton) {
                    // 跳转到订单页面
                    queryAllOrdersByUser();
                }
                // 如果选择继续购票，就停留在当前页面
            } else {
                // 如果订单状态不是已支付，显示基本信息
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("支付处理完成");
                alert.setHeaderText("支付已处理完成!");
                alert.setContentText("订单号: " + orderId + "\n支付已成功处理!");
                alert.initOwner(primaryStage);
                alert.showAndWait();
            }
        } catch (Exception e) {
            logMessage("⚠️ 获取订单详情失败: " + e.getMessage());
            // 即使获取详情失败，也显示基本成功信息
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("支付成功");
            alert.setHeaderText("支付处理完成!");
            alert.setContentText("订单号: " + orderId + "\n支付已成功处理!");
            alert.initOwner(primaryStage);
            alert.showAndWait();
        }
    }

    private void confirmPayment(String orderId) {
        new Thread(() -> {
            try {
                logMessage("💳 确认支付，订单号: " + orderId);
                Order beforeOrder = getTerminalService().queryOrderStatus(orderId);
                logMessage("🔍 支付前订单状态: " + (beforeOrder != null ? beforeOrder.getStatusDescription() : "null"));

                boolean paymentResult = getTerminalService().confirmPurchase(orderId);
                logMessage("💰 支付服务返回: " + paymentResult);

                Order afterOrder = getTerminalService().queryOrderStatus(orderId);
                logMessage("🔍 支付后订单状态: " + (afterOrder != null ? afterOrder.getStatusDescription() : "null"));

                Platform.runLater(() -> {
                    if (paymentResult) {
                        logMessage("✅ 购票成功! 订单已完成支付");
                        updateStatus("购票成功", "green");
                        showImmediatePaymentSuccess(orderId); // 使用新的成功对话框
                    } else {
                        logMessage("❌ 支付失败，订单已取消");
                        updateStatus("支付失败", "red");
                        showAlert(Alert.AlertType.ERROR, "支付失败", "支付处理失败");
                    }
                });
            } catch (Exception e) {
                logMessage("❌ 支付确认异常: " + e.getMessage());
                e.printStackTrace();
                Platform.runLater(() -> {
                    updateStatus("支付异常", "red");
                    showAlert(Alert.AlertType.ERROR, "支付失败", "支付确认异常: " + e.getMessage());
                });
            }
        }).start();
    }

    private void showSuccessDialog(String orderId) {
        try {
            Order order = getTerminalService().queryOrderStatus(orderId);
            if (order != null) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("购票成功");
                alert.setHeaderText("恭喜您购票成功!");
                alert.setContentText(String.format(
                        "订单号: %s\n车次: %s\n席位: %s\n人数: %d\n状态: %s\n金额: ¥%.2f\n\n祝您旅途愉快！",
                        order.getOrderId(), order.getRequest().getTrainId(),
                        order.getRequest().getSeatType(), order.getRequest().getPassengerCount(),
                        order.getStatus(), order.getTotalAmount()
                ));
                alert.initOwner(primaryStage);
                alert.showAndWait();
            }
        } catch (Exception e) {
            logMessage("⚠️ 获取订单详情失败: " + e.getMessage());
        }
    }

    // 替换原来的 showOrderQueryDialog 方法
    private void showOrderQueryDialog() {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("订单查询");
        dialog.setHeaderText("请选择查询方式");
        dialog.initOwner(primaryStage);

        VBox content = new VBox(15);
        content.setPadding(new Insets(20));

        Label titleLabel = new Label("订单查询方式");
        titleLabel.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");

        // 按订单号查询
        HBox orderIdBox = new HBox(10);
        orderIdBox.setAlignment(Pos.CENTER_LEFT);

        TextField orderIdField = new TextField();
        orderIdField.setPromptText("输入订单号");
        orderIdField.setPrefWidth(200);

        Button queryByIdBtn = new Button("查询");
        queryByIdBtn.setStyle("-fx-background-color: #2196f3; -fx-text-fill: white;");
        queryByIdBtn.setOnAction(e -> {
            String orderId = orderIdField.getText().trim();
            if (!orderId.isEmpty()) {
                dialog.close();
                queryOrderStatus(orderId);
            } else {
                showAlert(Alert.AlertType.WARNING, "提示", "请输入订单号");
            }
        });

        orderIdBox.getChildren().addAll(new Label("按订单号:"), orderIdField, queryByIdBtn);

        // 按用户查询所有订单
        Button queryAllBtn = new Button("查询我的所有订单");
        queryAllBtn.setStyle("-fx-background-color: #4caf50; -fx-text-fill: white; -fx-font-size: 14px;");
        queryAllBtn.setPrefWidth(200);
        queryAllBtn.setOnAction(e -> {
            dialog.close();
            queryAllOrdersByUser();
        });

        content.getChildren().addAll(titleLabel, orderIdBox, queryAllBtn);
        dialog.getDialogPane().setContent(content);

        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    /**
     * 查询当前用户的所有订单
     */
    private void queryAllOrdersByUser() {
        logMessage("正在查询当前用户的所有订单...");
        updateStatus("查询订单列表中...", "orange");

        new Thread(() -> {
            try {
                List<Order> allOrders = getTerminalService().getAllOrdersByTerminal(TerminalConfig.TERMINAL_ID);
                Platform.runLater(() -> {
                    if (allOrders.isEmpty()) {
                        logMessage("📭 未找到任何订单");
                        showAlert(Alert.AlertType.INFORMATION, "查询结果", "您还没有任何订单");
                    } else {
                        logMessage("✅ 找到 " + allOrders.size() + " 个订单");
                        showAllOrdersPanel(allOrders);
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 查询订单列表失败: " + e.getMessage());
                    updateStatus("查询失败", "red");
                    showAlert(Alert.AlertType.ERROR, "错误", "查询订单列表失败: " + e.getMessage());
                });
            }
        }).start();
    }

    // ==================== 修改订单查询界面 - 集成取消和退票功能 ====================

    private void showAllOrdersPanel(List<Order> orders) {
        VBox ordersPanel = new VBox(15);
        ordersPanel.setPadding(new Insets(20));
        ordersPanel.setStyle("-fx-background-color: white;");

        Label titleLabel = new Label("我的订单 (" + orders.size() + "个)");
        titleLabel.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #1e88e5;");

        TableView<Order> tableView = new TableView<>();
        tableView.setItems(FXCollections.observableArrayList(orders));
        tableView.setPrefHeight(400);

        // 创建表格列 - 适当调整各列宽度
        TableColumn<Order, String> orderIdCol = new TableColumn<>("订单号");
        orderIdCol.setCellValueFactory(new PropertyValueFactory<>("orderId"));
        orderIdCol.setPrefWidth(100);

        TableColumn<Order, String> trainIdCol = new TableColumn<>("车次");
        trainIdCol.setCellValueFactory(cellData ->
                new javafx.beans.property.SimpleStringProperty(cellData.getValue().getRequest().getTrainId()));
        trainIdCol.setPrefWidth(70);

        TableColumn<Order, String> travelDateCol = new TableColumn<>("乘车日期");
        travelDateCol.setCellValueFactory(cellData ->
                new javafx.beans.property.SimpleStringProperty(cellData.getValue().getRequest().getFormattedTravelDate()));
        travelDateCol.setPrefWidth(90);

        TableColumn<Order, String> seatTypeCol = new TableColumn<>("席位");
        seatTypeCol.setCellValueFactory(cellData ->
                new javafx.beans.property.SimpleStringProperty(cellData.getValue().getRequest().getSeatType()));
        seatTypeCol.setPrefWidth(70);

        TableColumn<Order, Integer> passengerCol = new TableColumn<>("人数");
        passengerCol.setCellValueFactory(cellData ->
                new javafx.beans.property.SimpleIntegerProperty(cellData.getValue().getRequest().getPassengerCount()).asObject());
        passengerCol.setPrefWidth(50);

        TableColumn<Order, Double> amountCol = new TableColumn<>("金额");
        amountCol.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        amountCol.setPrefWidth(70);
        amountCol.setCellFactory(col -> new TableCell<Order, Double>() {
            @Override
            protected void updateItem(Double amount, boolean empty) {
                super.updateItem(amount, empty);
                if (empty || amount == null) {
                    setText(null);
                } else {
                    setText(String.format("¥%.2f", amount));
                    setStyle("-fx-text-fill: #e65100; -fx-font-weight: bold;");
                }
            }
        });

        TableColumn<Order, String> statusCol = new TableColumn<>("状态");
        statusCol.setCellValueFactory(cellData ->
                new javafx.beans.property.SimpleStringProperty(cellData.getValue().getStatusDescription()));
        statusCol.setPrefWidth(80);
        statusCol.setCellFactory(col -> new TableCell<Order, String>() {
            @Override
            protected void updateItem(String status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(status);
                    Order order = getTableView().getItems().get(getIndex());
                    switch (order.getStatus()) {
                        case PAID:
                            setStyle("-fx-text-fill: #4caf50; -fx-font-weight: bold;");
                            break;
                        case PENDING_PAYMENT:
                            setStyle("-fx-text-fill: #ff9800; -fx-font-weight: bold;");
                            break;
                        case CANCELLED:
                        case TIMEOUT:
                            setStyle("-fx-text-fill: #f44336;");
                            break;
                        default:
                            setStyle("-fx-text-fill: #666;");
                    }
                }
            }
        });

        TableColumn<Order, String> createTimeCol = new TableColumn<>("创建时间");
        createTimeCol.setCellValueFactory(cellData ->
                new javafx.beans.property.SimpleStringProperty(
                        cellData.getValue().getCreateTime().format(DateTimeFormatter.ofPattern("MM-dd HH:mm"))));
        createTimeCol.setPrefWidth(90);

        // 操作列 - 修复按钮高度问题
        TableColumn<Order, Void> actionCol = new TableColumn<>("操作");
        actionCol.setPrefWidth(300);
        actionCol.setCellFactory(col -> new TableCell<Order, Void>() {
            private final HBox buttonBox = new HBox(5);
            private final Button detailBtn = createFixedHeightButton("详情", "#2196f3", 60);
            private final Button cancelBtn = createFixedHeightButton("取消", "#ff9800", 60);
            private final Button payBtn = createFixedHeightButton("支付", "#4caf50", 60);
            private final Button refundBtn = createFixedHeightButton("退票", "#f44336", 60);

            {
                buttonBox.setAlignment(Pos.CENTER_LEFT);

                // 设置按钮事件
                detailBtn.setOnAction(e -> {
                    Order order = getTableView().getItems().get(getIndex());
                    showOrderDetailsDialog(order);
                });

                cancelBtn.setOnAction(e -> {
                    Order order = getTableView().getItems().get(getIndex());
                    if (order.canBeCancelled()) {
                        showCancelOrderConfirmation(order);
                    } else {
                        showAlert(Alert.AlertType.WARNING, "提示", "该订单无法取消");
                    }
                });

                payBtn.setOnAction(e -> {
                    Order order = getTableView().getItems().get(getIndex());
                    if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
                        showContinuePaymentDialog(order);
                    }
                });

                refundBtn.setOnAction(e -> {
                    Order order = getTableView().getItems().get(getIndex());
                    if (order.canBeRefunded()) {
                        processRefundApplication(order);
                    } else {
                        showAlert(Alert.AlertType.WARNING, "提示", "该订单无法退票");
                    }
                });

                buttonBox.getChildren().addAll(detailBtn, cancelBtn, payBtn, refundBtn);
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) {
                    setGraphic(null);
                } else {
                    Order order = getTableView().getItems().get(getIndex());

                    // 根据订单状态显示不同的操作按钮
                    detailBtn.setVisible(true);
                    cancelBtn.setVisible(order.canBeCancelled());
                    payBtn.setVisible(order.getStatus() == OrderStatus.PENDING_PAYMENT);
                    refundBtn.setVisible(order.canBeRefunded());

                    setGraphic(buttonBox);
                }
            }
        });

        tableView.getColumns().addAll(orderIdCol, trainIdCol, travelDateCol, seatTypeCol,
                passengerCol, amountCol, statusCol, createTimeCol, actionCol);

        HBox buttonBox = new HBox(10);
        Button refreshBtn = new Button("刷新列表");
        refreshBtn.setStyle("-fx-background-color: #4caf50; -fx-text-fill: white; -fx-padding: 8 16;");
        refreshBtn.setOnAction(e -> queryAllOrdersByUser());

        Button backBtn = new Button("返回首页");
        backBtn.setStyle("-fx-background-color: #757575; -fx-text-fill: white; -fx-padding: 8 16;");
        backBtn.setOnAction(e -> centerContent.getChildren().setAll(createWelcomePanel()));

        buttonBox.getChildren().addAll(refreshBtn, backBtn);

        ordersPanel.getChildren().addAll(titleLabel, tableView, buttonBox);
        centerContent.getChildren().setAll(ordersPanel);
    }

    /**
     * 创建操作按钮的辅助方法
     */
    private Button createFixedHeightButton(String text, String color, double width) {
        Button button = new Button(text);
        button.setStyle(String.format(
                "-fx-background-color: %s; " +
                        "-fx-text-fill: white; " +
                        "-fx-font-size: 12px; " +
                        "-fx-font-weight: bold; " +
                        "-fx-pref-width: %.0f; " +
                        "-fx-pref-height: 32; " +  // 增加高度
                        "-fx-min-width: %.0f; " +
                        "-fx-min-height: 32; " +   // 增加最小高度
                        "-fx-padding: 6 8; " +     // 设置内边距
                        "-fx-border-radius: 4; " + // 圆角
                        "-fx-background-radius: 4;",
                color, width, width
        ));
        return button;
    }


    /**
     * 继续支付对话框
     */
    private void showContinuePaymentDialog(Order order) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("继续支付");
        alert.setHeaderText("确认支付订单吗？");
        alert.setContentText(String.format(
                "订单号: %s\n车次: %s\n席位: %s\n人数: %d\n金额: ¥%.2f\n\n确认立即支付？",
                order.getOrderId(), order.getRequest().getTrainId(),
                order.getRequest().getSeatType(), order.getRequest().getPassengerCount(),
                order.getTotalAmount()
        ));
        alert.initOwner(primaryStage);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            processContinuePayment(order.getOrderId());
        }
    }

    /**
     * 处理继续支付 - 修复版本
     */
    private void processContinuePayment(String orderId) {
        logMessage("🔄 处理继续支付，订单号: " + orderId);
        updateStatus("支付处理中...", "orange");

        new Thread(() -> {
            try {
                // 首先检查订单状态是否仍然可以支付
                Order currentOrder = getTerminalService().queryOrderStatus(orderId);
                if (currentOrder == null) {
                    Platform.runLater(() -> {
                        logMessage("❌ 订单不存在: " + orderId);
                        showAlert(Alert.AlertType.ERROR, "支付失败", "订单不存在");
                        updateStatus("支付失败", "red");
                    });
                    return;
                }

                logMessage("🔍 支付前订单状态: " + currentOrder.getStatusDescription());

                if (currentOrder.getStatus() != OrderStatus.PENDING_PAYMENT) {
                    Platform.runLater(() -> {
                        logMessage("❌ 订单状态已变更，无法支付: " + currentOrder.getStatusDescription());
                        showAlert(Alert.AlertType.WARNING, "支付失败",
                                "订单状态已变更为: " + currentOrder.getStatusDescription() + "，无法继续支付");
                        updateStatus("支付失败", "red");
                        // 刷新订单列表
                        queryAllOrdersByUser();
                    });
                    return;
                }

                // 检查是否已超时
                if (currentOrder.isLockExpired()) {
                    Platform.runLater(() -> {
                        logMessage("❌ 订单已超时，无法支付");
                        showAlert(Alert.AlertType.WARNING, "支付失败", "订单已超过支付时间，无法继续支付");
                        updateStatus("支付失败", "red");
                        // 刷新订单列表
                        queryAllOrdersByUser();
                    });
                    return;
                }

                // 执行支付
                logMessage("💳 调用支付服务...");
                boolean paymentResult = getTerminalService().confirmPurchase(orderId);
                logMessage("💰 支付服务返回结果: " + paymentResult);

                // 无论支付成功与否，都刷新订单列表
                Platform.runLater(() -> {
                    if (paymentResult) {
                        logMessage("✅ 支付服务返回成功! 订单号: " + orderId);
                        updateStatus("支付成功", "green");

                        // 延迟一下再显示成功对话框，确保状态已更新
                        new Thread(() -> {
                            try {
                                Thread.sleep(1000);
                                Platform.runLater(() -> {
                                    showPaymentSuccessDialog(orderId);
                                    // 刷新订单列表以更新状态
                                    queryAllOrdersByUser();
                                });
                            } catch (InterruptedException e) {
                                Platform.runLater(() -> queryAllOrdersByUser());
                            }
                        }).start();
                    } else {
                        logMessage("❌ 支付服务返回失败，订单号: " + orderId);
                        updateStatus("支付失败", "red");
                        showAlert(Alert.AlertType.ERROR, "支付失败", "支付处理失败，请重试");
                        // 刷新订单列表
                        queryAllOrdersByUser();
                    }
                });
            } catch (Exception e) {
                logMessage("❌ 支付处理异常: " + e.getMessage());
                e.printStackTrace();
                Platform.runLater(() -> {
                    updateStatus("支付异常", "red");
                    showAlert(Alert.AlertType.ERROR, "支付失败", "支付处理异常: " + e.getMessage());
                    // 刷新订单列表
                    queryAllOrdersByUser();
                });
            }
        }).start();
    }

    /**
     * 支付成功对话框
     */
    private void showPaymentSuccessDialog(String orderId) {
        try {
            Order order = getTerminalService().queryOrderStatus(orderId);
            if (order != null && order.getStatus() == OrderStatus.PAID) {
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.setTitle("支付成功");
                alert.setHeaderText("恭喜您支付成功!");
                alert.setContentText(String.format(
                        "订单号: %s\n车次: %s\n席位: %s\n人数: %d\n状态: %s\n金额: ¥%.2f\n\n祝您旅途愉快！",
                        order.getOrderId(), order.getRequest().getTrainId(),
                        order.getRequest().getSeatType(), order.getRequest().getPassengerCount(),
                        order.getStatusDescription(), order.getTotalAmount()
                ));
                alert.initOwner(primaryStage);
                alert.showAndWait();
            }
        } catch (Exception e) {
            logMessage("⚠️ 获取订单详情失败: " + e.getMessage());
            // 即使获取详情失败，也显示基本成功信息
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("支付成功");
            alert.setHeaderText("支付处理完成!");
            alert.setContentText("订单号: " + orderId + "\n支付已成功处理!");
            alert.initOwner(primaryStage);
            alert.showAndWait();
        }
    }

    /**
     * 取消订单确认对话框
     */
    private void showCancelOrderConfirmation(Order order) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("确认取消");
        alert.setHeaderText("确认取消订单吗？");
        alert.setContentText(String.format(
                "订单号: %s\n车次: %s\n席位: %s\n人数: %d\n\n取消后不可恢复！",
                order.getOrderId(), order.getRequest().getTrainId(),
                order.getRequest().getSeatType(), order.getRequest().getPassengerCount()
        ));
        alert.initOwner(primaryStage);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            cancelOrder(order.getOrderId());
        }
    }

    private void queryOrderStatus(String orderId) {
        logMessage("正在查询订单: " + orderId);
        updateStatus("查询订单中...", "orange");

        new Thread(() -> {
            try {
                Order order = getTerminalService().queryOrderStatus(orderId);
                Platform.runLater(() -> {
                    if (order == null) {
                        logMessage("❌ 订单不存在: " + orderId);
                        showAlert(Alert.AlertType.WARNING, "查询结果", "订单不存在");
                    } else {
                        showOrderDetailsDialog(order);
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 查询订单失败: " + e.getMessage());
                    updateStatus("查询失败", "red");
                });
            }
        }).start();
    }

    private void showOrderDetailsDialog(Order order) {
        String statusColor = order.getStatus() == OrderStatus.PAID ? "#4caf50" :
                order.getStatus() == OrderStatus.PENDING_PAYMENT ? "#ff9800" : "#f44336";

        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("订单详情");
        alert.setHeaderText("订单信息");
        alert.setContentText(String.format(
                "订单号: %s\n车次: %s\n席位: %s\n人数: %d\n状态: %s\n金额: ¥%.2f\n创建时间: %s",
                order.getOrderId(), order.getRequest().getTrainId(),
                order.getRequest().getSeatType(), order.getRequest().getPassengerCount(),
                order.getStatus(), order.getTotalAmount(), order.getCreateTime()
        ));
        alert.initOwner(primaryStage);
        alert.showAndWait();
    }

    private void showCancelOrderDialog() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("订单取消");
        dialog.setHeaderText("请输入要取消的订单号");
        dialog.setContentText("订单号:");
        dialog.initOwner(primaryStage);

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(this::cancelOrder);
    }

    private void cancelOrder(String orderId) {
        cleanupOrderState(orderId);
        new Thread(() -> {
            try {
                boolean result = getTerminalService().cancelOrder(orderId);
                Platform.runLater(() -> {
                    if (result) {
                        logMessage("✅ 订单取消成功: " + orderId);
                        showAlert(Alert.AlertType.INFORMATION, "成功", "订单取消成功");
                    } else {
                        logMessage("❌ 订单取消失败: " + orderId);
                        showAlert(Alert.AlertType.ERROR, "失败", "订单取消失败");
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 取消订单失败: " + e.getMessage());
                    showAlert(Alert.AlertType.ERROR, "错误", "取消订单失败: " + e.getMessage());
                });
            }
        }).start();
    }

    private void showRefundDialog() {
        logMessage("正在查询可退票订单...");
        updateStatus("查询可退票订单中...", "orange");

        new Thread(() -> {
            try {
                List<Order> refundableOrders = getTerminalService().getRefundableOrders();
                Platform.runLater(() -> {
                    if (refundableOrders.isEmpty()) {
                        logMessage("⚠️ 没有找到可退票的订单");
                        showAlert(Alert.AlertType.INFORMATION, "提示", "没有找到可退票的订单");
                    } else {
                        showRefundOrderSelection(refundableOrders);
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 查询可退票订单失败: " + e.getMessage());
                    updateStatus("查询失败", "red");
                });
            }
        }).start();
    }

    private void showRefundOrderSelection(List<Order> refundableOrders) {
        Dialog<Order> dialog = new Dialog<>();
        dialog.setTitle("选择退票订单");
        dialog.setHeaderText("请选择要退票的订单");
        dialog.initOwner(primaryStage);

        ListView<Order> listView = new ListView<>();
        listView.setItems(FXCollections.observableArrayList(refundableOrders));
        listView.setCellFactory(lv -> new ListCell<Order>() {
            @Override
            protected void updateItem(Order order, boolean empty) {
                super.updateItem(order, empty);
                if (empty || order == null) {
                    setText(null);
                } else {
                    setText(String.format("订单号: %s | 车次: %s | 席位: %s | 金额: ¥%.2f",
                            order.getOrderId(), order.getRequest().getTrainId(),
                            order.getRequest().getSeatType(), order.getTotalAmount()));
                }
            }
        });

        VBox content = new VBox(10);
        content.setPadding(new Insets(15));
        content.getChildren().addAll(new Label("可退票订单列表:"), listView);
        dialog.getDialogPane().setContent(content);

        ButtonType refundButtonType = new ButtonType("申请退票", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(refundButtonType, ButtonType.CANCEL);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == refundButtonType) {
                return listView.getSelectionModel().getSelectedItem();
            }
            return null;
        });

        Optional<Order> result = dialog.showAndWait();
        result.ifPresent(this::processRefundApplication);
    }

    private void processRefundApplication(Order order) {
        try {
            // 检查是否为商务座
            String seatType = order.getRequest().getSeatType();
            if ("商务座".equals(seatType) || "商务票".equals(seatType)) {
                showBusinessClassRefundAlert();
                return;
            }

            RefundPolicy policy = getTerminalService().queryRefundPolicy(order.getOrderId());

            if (!policy.isAllowRefund()) {
                showAlert(Alert.AlertType.WARNING, "提示", "该票种不支持退票");
                return;
            }

            double serviceFee = policy.calculateServiceFee(order.getTotalAmount());
            double refundAmount = policy.calculateRefundAmount(order.getTotalAmount());

            TextInputDialog reasonDialog = new TextInputDialog("行程变更");
            reasonDialog.setTitle("退票原因");
            reasonDialog.setHeaderText("请输入退票原因");
            reasonDialog.setContentText("退票原因:");
            reasonDialog.initOwner(primaryStage);

            Optional<String> reasonResult = reasonDialog.showAndWait();
            reasonResult.ifPresent(reason -> {
                confirmRefundApplication(order, policy, refundAmount, serviceFee, reason);
            });

        } catch (Exception e) {
            logMessage("❌ 查询退票策略失败: " + e.getMessage());
            showAlert(Alert.AlertType.ERROR, "错误", "查询退票策略失败: " + e.getMessage());
        }
    }

    private void showBusinessClassRefundAlert() {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("退票限制");
        alert.setHeaderText("商务座车票退票说明");
        alert.setContentText(getBusinessClassRefundExplanation());
        alert.initOwner(primaryStage);
        alert.showAndWait();
    }

    private String getBusinessClassRefundExplanation() {
        return "尊敬的旅客：\n\n" +
                "根据铁路部门规定，商务座车票暂不支持在线退票，原因如下：\n\n" +
                "📋 **商务座服务特性：**\n" +
                "   • 提供专属候车服务\n" +
                "   • 配备专用安检通道\n" +
                "   • 享受贵宾休息室\n" +
                "   • 包含餐饮等服务\n\n" +
                "💡 **退票处理方式：**\n" +
                "   • 请携带购票证件原件\n" +
                "   • 至车站售票窗口办理\n" +
                "   • 发车前均可办理\n" +
                "   • 按规定收取退票费\n\n" +
                "📞 **客服咨询：**\n" +
                "   如有疑问，请拨打12306客服热线";
    }

    private void confirmRefundApplication(Order order, RefundPolicy policy, double refundAmount, double serviceFee, String reason) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("确认退票");
        alert.setHeaderText("请确认退票申请");
        alert.setContentText(String.format(
                "订单号: %s\n车次: %s\n原金额: ¥%.2f\n手续费: ¥%.2f\n退款金额: ¥%.2f\n退票原因: %s\n\n确认申请退票吗?",
                order.getOrderId(), order.getRequest().getTrainId(), order.getTotalAmount(),
                serviceFee, refundAmount, reason
        ));
        alert.initOwner(primaryStage);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            submitRefundRequest(order.getOrderId(), reason);
        }
    }

    private void submitRefundRequest(String orderId, String reason) {
        logMessage("🔄 提交退票申请...");
        updateStatus("处理退票中...", "orange");

        new Thread(() -> {
            try {
                RefundResult result = getTerminalService().applyRefund(orderId, reason);
                Platform.runLater(() -> {
                    if (result.isSuccess()) {
                        logMessage("✅ " + result.getMessage());
                        showRefundSuccessDialog(result);
                    } else {
                        logMessage("❌ " + result.getMessage());
                        showAlert(Alert.AlertType.ERROR, "退票失败", result.getMessage());
                    }
                    updateStatus("就绪", "green");
                });
            } catch (Exception e) {
                Platform.runLater(() -> {
                    logMessage("❌ 退票申请失败: " + e.getMessage());
                    updateStatus("退票失败", "red");
                });
            }
        }).start();
    }

    private void showRefundSuccessDialog(RefundResult result) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("退票成功");
        alert.setHeaderText("退票申请已提交成功!");
        alert.setContentText(String.format(
                "退款单号: %s\n退款金额: ¥%.2f\n手续费: ¥%.2f\n原支付金额: ¥%.2f\n退款时间: %s\n\n预计3-5个工作日到账",
                result.getRefundId(), result.getRefundAmount(), result.getServiceFee(),
                result.getOriginalAmount(), result.getRefundTime()
        ));
        alert.initOwner(primaryStage);
        alert.showAndWait();
    }

    private void showSystemStatus() {
        try {
            TerminalStatus status = getTerminalService().getTerminalStatus();
            boolean health = getTerminalService().checkSystemHealth();

            StringBuilder statusText = new StringBuilder();
            statusText.append("=== 系统状态 ===\n");
            statusText.append("终端ID: ").append(status.getTerminalId()).append("\n");
            statusText.append("终端类型: ").append(status.getTerminalType()).append("\n");
            statusText.append("在线状态: ").append(status.isOnline() ? "在线" : "离线").append("\n");
            statusText.append("最后心跳: ").append(status.getLastHeartbeat()).append("\n");
            statusText.append("运行时长: ").append(status.getUptimeMinutes()).append(" 分钟\n");
            statusText.append("已处理订单: ").append(status.getProcessedOrders()).append("\n");
            statusText.append("系统健康: ").append(health ? "正常" : "异常").append("\n");

            try {
                List<Order> refundableOrders = getTerminalService().getRefundableOrders();
                statusText.append("可退票订单: ").append(refundableOrders.size()).append(" 个");
            } catch (Exception e) {
                statusText.append("可退票订单: 查询失败");
            }

            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("系统状态");
            alert.setHeaderText("当前系统运行状态");
            alert.setContentText(statusText.toString());
            alert.initOwner(primaryStage);
            alert.showAndWait();
        } catch (Exception e) {
            showAlert(Alert.AlertType.ERROR, "错误", "获取系统状态失败: " + e.getMessage());
        }
    }

    private void exitSystem() {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("退出系统");
        alert.setHeaderText("确认退出购票终端系统吗?");
        alert.setContentText("退出前将自动注销终端");
        alert.initOwner(primaryStage);

        Optional<ButtonType> result = alert.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            logMessage("正在退出系统...");

            new Thread(() -> {
                boolean success = getTerminalService().unregisterTerminal();
                Platform.runLater(() -> {
                    if (success) {
                        logMessage("✅ 终端注销成功");
                    } else {
                        logMessage("⚠️ 终端注销失败");
                    }
                    logMessage("感谢使用中国铁路购票系统! 再见! 👋");
                    Platform.exit();
                    System.exit(0);
                });
            }).start();
        }
    }




    // ==================== 工具方法 ====================

    private void logMessage(String message) {
        String timestamp = LocalDateTime.now().format(timeFormatter);
        Platform.runLater(() -> {
            logTextArea.appendText(String.format("[%s] %s\n", timestamp, message));
            // 自动滚动到底部
            logTextArea.setScrollTop(Double.MAX_VALUE);
        });
    }

    private void updateStatus(String status, String color) {
        Platform.runLater(() -> {
            statusLabel.setText("状态: " + status);
            statusLabel.setStyle(String.format("-fx-text-fill: %s; -fx-font-weight: bold;", color));
        });
    }

    private void showAlert(Alert.AlertType alertType, String title, String content) {
        Platform.runLater(() -> {
            Alert alert = new Alert(alertType);
            alert.setTitle(title);
            alert.setHeaderText(null);
            alert.setContentText(content);
            alert.initOwner(primaryStage);
            alert.showAndWait();
        });
    }


    /**
     * 调试方法：检查车次数据获取情况
     */
    private void debugTrainData(List<Train> trains) {
        System.out.println("=== 车次数据调试信息 ===");
        System.out.println("获取到的车次数量: " + trains.size());

        for (int i = 0; i < Math.min(trains.size(), 3); i++) {
            Train train = trains.get(i);
            System.out.println("车次 " + (i+1) + ": " + train.getTrainId() +
                    " - " + train.getFromStation() + " → " + train.getToStation() +
                    " - 余票: " + train.getSeatInventory());
        }
        System.out.println("=====================");
    }

    /**
     * 清理资源
     */
    public void cleanup() {
        logMessage("正在清理资源...");
        // 🔧 新增：清理所有订单定时器
        for (Timeline timeline : orderTimelines.values()) {
            timeline.stop();
        }
        orderTimelines.clear();
        handledTimeoutOrders.clear();
        logMessage("资源清理完成");
    }

    /**
     * 兼容旧版本的start方法（无参数）
     */
    public void start() {
        // 创建一个新的Stage来启动应用
        Stage stage = new Stage();
        start(stage);
    }
}