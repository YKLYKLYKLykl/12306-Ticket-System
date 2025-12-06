package com.bupt.ticket.terminal.ui;

import com.bupt.ticket.common.constants.TestMode;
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
 * 购票终端用户界面 - 最终修复编译错误版 (修复 setAction 拼写错误)
 */
public class TerminalFXUI {

    // 通过代理工厂获取服务
    private TerminalService getTerminalService() {
        return TerminalServiceProxy.getInstance();
    }

    private Stage primaryStage;
    private BorderPane rootLayout;
    private TextArea logTextArea;
    private ObservableList<Train> trainList;
    private Label statusLabel;
    private DateTimeFormatter timeFormatter;
    private StackPane centerContent;
    private VBox resultBox;

    private final Set<String> handledTimeoutOrders = new HashSet<>();
    private final Map<String, Timeline> orderTimelines = new HashMap<>();

    public TerminalFXUI() {
        this.trainList = FXCollections.observableArrayList();
        this.timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss");
    }

    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;
        this.primaryStage.setTitle("中国铁路购票系统 - 终端版 (支持选座)");

        initRootLayout();
        show12306Layout();
        registerTerminal();
    }

    /**
     * 清理资源 (供主程序调用)
     */
    public void cleanup() {
        logMessage("正在清理资源...");
        for (Timeline timeline : orderTimelines.values()) {
            timeline.stop();
        }
        orderTimelines.clear();
        handledTimeoutOrders.clear();
        if (primaryStage != null) {
            Platform.runLater(() -> primaryStage.close());
        }
    }

    private void initRootLayout() {
        rootLayout = new BorderPane();
        rootLayout.setPrefSize(1200, 800);

        // 状态栏
        HBox statusBar = new HBox(10);
        statusBar.setPadding(new Insets(10));
        statusBar.setStyle("-fx-background-color: #f8f9fa; -fx-border-color: #dee2e6; -fx-border-width: 0 0 1 0;");

        statusLabel = new Label("初始化...");
        statusLabel.setStyle("-fx-text-fill: orange; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label info = new Label("ID: " + TerminalConfig.getDynamicTerminalId());
        statusBar.getChildren().addAll(new Label("终端状态:"), statusLabel, spacer, info);
        rootLayout.setTop(statusBar);

        // 日志区
        VBox logBox = new VBox(5);
        logBox.setPadding(new Insets(5));
        logTextArea = new TextArea();
        logTextArea.setPrefHeight(120);
        logTextArea.setEditable(false);
        logBox.getChildren().addAll(new Label("系统日志:"), logTextArea);
        rootLayout.setBottom(logBox);

        Scene scene = new Scene(rootLayout);
        try {
            scene.getStylesheets().add(getClass().getResource("/styles/terminal.css").toExternalForm());
        } catch (Exception e) {
            // 忽略样式加载错误
        }
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    private void show12306Layout() {
        BorderPane main = new BorderPane();
        main.setLeft(createLeftMenu());
        centerContent = new StackPane();
        centerContent.setPadding(new Insets(10));
        centerContent.getChildren().add(createWelcomePanel());
        main.setCenter(centerContent);
        rootLayout.setCenter(main);
    }

    private VBox createLeftMenu() {
        VBox menu = new VBox(10);
        menu.setPadding(new Insets(20));
        menu.setPrefWidth(200);
        menu.setStyle("-fx-background-color: #2c3e50;");

        Button btn1 = createMenuButton("车票预订", "🔍");
        btn1.setOnAction(e -> showTicketQueryAndBookPanel());

        Button btn2 = createMenuButton("我的订单", "📋");
        btn2.setOnAction(e -> queryAllOrdersByUser());

        Button btn3 = createMenuButton("退票办理", "💸");
        btn3.setOnAction(e -> showRefundDialog());

        Button btn4 = createMenuButton("系统状态", "📊");
        btn4.setOnAction(e -> showSystemStatus());

        Button btn5 = createMenuButton("退出系统", "🚪");
        btn5.setOnAction(e -> exitSystem());

        menu.getChildren().addAll(btn1, btn2, btn3, btn4, btn5);
        return menu;
    }

    private Button createMenuButton(String text, String icon) {
        Button btn = new Button(icon + " " + text);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(40);
        btn.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left; -fx-cursor: hand;");
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #34495e; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left;"));
        return btn;
    }

    private VBox createWelcomePanel() {
        VBox box = new VBox(20);
        box.setAlignment(Pos.CENTER);
        Label title = new Label("欢迎使用铁路购票系统");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: bold; -fx-text-fill: #2c3e50;");
        box.getChildren().add(title);
        return box;
    }

    // ==================== 业务逻辑：车票预订 (含选座) ====================

    private void showTicketQueryAndBookPanel() {
        VBox mainPanel = new VBox(15);
        mainPanel.setStyle("-fx-background-color: white; -fx-padding: 20;");

        Label title = new Label("车票预订");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        // 查询条件
        HBox queryBar = new HBox(10);
        queryBar.setAlignment(Pos.CENTER_LEFT);
        DatePicker datePicker = new DatePicker(LocalDate.now());
        TextField fromField = new TextField(); fromField.setPromptText("出发地");
        TextField toField = new TextField(); toField.setPromptText("目的地");
        Button queryBtn = new Button("查询");
        queryBtn.setOnAction(e -> queryTrainsByConditions(datePicker.getValue().toString(), fromField.getText(), toField.getText()));

        Button refreshBtn = new Button("刷新列表");
        refreshBtn.setOnAction(e -> refreshTrainList());

        queryBar.getChildren().addAll(new Label("日期:"), datePicker, fromField, toField, queryBtn, refreshBtn);

        resultBox = new VBox(10);
        mainPanel.getChildren().addAll(title, queryBar, resultBox);
        centerContent.getChildren().setAll(mainPanel);

        autoLoadTodayTrains();
    }

    private void autoLoadTodayTrains() {
        new Thread(() -> {
            try {
                String today = LocalDate.now().toString();
                List<Train> trains = getTerminalService().queryTrainsByDate(today);
                Platform.runLater(() -> updateTrainTable(trains));
            } catch (Exception e) {
                Platform.runLater(() -> logMessage("自动加载失败: " + e.getMessage()));
            }
        }).start();
    }

    private void refreshTrainList() {
        logMessage("刷新车次列表...");
        new Thread(() -> {
            try {
                List<Train> trains = getTerminalService().refreshTrainList();
                Platform.runLater(() -> updateTrainTable(trains));
            } catch (Exception e) {
                Platform.runLater(() -> logMessage("刷新失败: " + e.getMessage()));
            }
        }).start();
    }

    private void queryTrainsByConditions(String date, String from, String to) {
        logMessage("查询车次: " + date + " " + from + "->" + to);
        new Thread(() -> {
            try {
                List<Train> trains = getTerminalService().queryTrainsByDate(date);
                List<Train> filtered = trains.stream()
                        .filter(t -> from.isEmpty() || t.getFromStation().contains(from))
                        .filter(t -> to.isEmpty() || t.getToStation().contains(to))
                        .collect(Collectors.toList());
                Platform.runLater(() -> updateTrainTable(filtered));
            } catch (Exception e) {
                Platform.runLater(() -> logMessage("查询失败: " + e.getMessage()));
            }
        }).start();
    }

    private void updateTrainTable(List<Train> trains) {
        resultBox.getChildren().clear();
        if (trains.isEmpty()) {
            resultBox.getChildren().add(new Label("暂无车次数据"));
            return;
        }

        TableView<Train> table = new TableView<>(FXCollections.observableArrayList(trains));
        table.setPrefHeight(400);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<Train, String> idCol = new TableColumn<>("车次");
        idCol.setCellValueFactory(new PropertyValueFactory<>("trainId"));

        TableColumn<Train, String> routeCol = new TableColumn<>("行程");
        routeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFromStation() + " → " + d.getValue().getToStation()));

        TableColumn<Train, String> timeCol = new TableColumn<>("时间");
        timeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDepartureTime() + " - " + d.getValue().getArrivalTime()));

        TableColumn<Train, String> seatCol = new TableColumn<>("余票");
        seatCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSeatInventory().toString()));

        TableColumn<Train, Void> actionCol = new TableColumn<>("操作");
        actionCol.setCellFactory(col -> new TableCell<Train, Void>() {
            private final Button btn = new Button("预订");
            {
                btn.setStyle("-fx-background-color: #ff9800; -fx-text-fill: white;");
                btn.setOnAction(e -> showQuickBookDialog(getTableView().getItems().get(getIndex())));
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btn);
            }
        });

        table.getColumns().addAll(idCol, routeCol, timeCol, seatCol, actionCol);
        resultBox.getChildren().add(table);
    }

// ==================== 修复：确保选座按钮显示的弹窗方法 ====================

    /**
     * 快速预订对话框 (强制显示选座按钮)
     */
    private void showQuickBookDialog(Train train) {
        Dialog<PurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle("车票预订");
        dialog.setHeaderText("预订 " + train.getTrainId());
        dialog.initOwner(primaryStage);
        dialog.setResizable(true);

        GridPane grid = new GridPane();
        grid.setHgap(15); grid.setVgap(15); grid.setPadding(new Insets(20));
        grid.setStyle("-fx-background-color: white;");

        // 1. 车次信息
        Label info = new Label(train.getTrainId() + " (" + train.getFromStation() + "-" + train.getToStation() + ")");
        info.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e88e5; -fx-font-size: 14px;");
        grid.add(new Label("车次信息:"), 0, 0); grid.add(info, 1, 0);

        // 2. 席位类型 & 3. 人数选择 (提前定义以供调用)
        ComboBox<String> seatCombo = new ComboBox<>();
        Spinner<Integer> spinner = new Spinner<>(1, 5, 1);

        // 4. 选座容器 (HBox)
        HBox seatBox = new HBox(10); // 按钮容器
        List<ToggleButton> seatButtons = new ArrayList<>(); // 保存当前的按钮引用

        // --- 席位下拉框逻辑 ---
        train.getSeatInventory().forEach((k, v) -> { if(v > 0) seatCombo.getItems().add(k); });
        if(seatCombo.getItems().isEmpty()) seatCombo.getItems().add("无票");

        // 监听席位切换，动态更新布局
        seatCombo.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                updateSeatLayout(seatBox, seatButtons, newVal, spinner);
            }
        });
        // 默认选中第一项
        seatCombo.getSelectionModel().select(0);

        grid.add(new Label("席位类型:"), 0, 1); grid.add(seatCombo, 1, 1);

        // --- 选座 UI ---
        Label seatTitle = new Label("在线选座:");
        seatTitle.setStyle("-fx-font-weight: bold;");
        grid.add(seatTitle, 0, 2);

        VBox seatContainer = new VBox(8);
        Label tipLabel = new Label("* 橙色为已选，数量不能超过乘车人数");
        tipLabel.setStyle("-fx-text-fill: #888; -fx-font-size: 11px;");
        seatContainer.getChildren().addAll(seatBox, tipLabel);

        grid.add(seatContainer, 1, 2);

        // --- 人数选择逻辑 ---
        // 监听人数变化，如果人数减少，自动取消多余的选中
        spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
            long selectedCount = seatButtons.stream().filter(ToggleButton::isSelected).count();
            if (selectedCount > newVal) {
                // 如果人数减少，简单粗暴全部清除，让用户重选，防止逻辑混乱
                seatButtons.forEach(b -> b.setSelected(false));
                updateSeatButtonStyles(seatButtons); // 更新颜色
            }
        });

        grid.add(new Label("乘车人数:"), 0, 3); grid.add(spinner, 1, 3);

        // ✨【新增代码 START】✨ 并发测试模式选择
        // 只有开发/测试人员才知道怎么用这个功能
        ComboBox<com.bupt.ticket.common.constants.TestMode> testModeCombo = new ComboBox<>();
        testModeCombo.getItems().addAll(TestMode.values());
        testModeCombo.setValue(TestMode.NORMAL); // 默认为正常模式

        // 为了美观，可以加一个 Tooltip
        testModeCombo.setTooltip(new Tooltip("选择并发测试场景 (仅用于演示Bug)"));

        // 稍微用一点红色提示，表明这是高级功能
        Label modeLabel = new Label("测试模式:");
        modeLabel.setStyle("-fx-text-fill: #d32f2f; -fx-font-weight: bold;");

        grid.add(modeLabel, 0, 4);
        grid.add(testModeCombo, 1, 4);

        dialog.getDialogPane().setContent(grid);
        ButtonType okType = new ButtonType("提交订单", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);

        // ✨【新增代码 START】✨ 往返票选择（简单版）
        HBox roundTripBox = new HBox(10);
        CheckBox roundTripCheck = new CheckBox("购买往返票");
        Label returnTrainLabel = new Label("返程车次:");
        ComboBox<String> returnTrainCombo = new ComboBox<>();
        returnTrainLabel.setVisible(false);
        returnTrainCombo.setVisible(false);

        // 监听往返票复选框变化
        roundTripCheck.selectedProperty().addListener((obs, oldVal, newVal) -> {
            returnTrainLabel.setVisible(newVal);
            returnTrainCombo.setVisible(newVal);

            if (newVal) {
                // 自动填充返程车次选项（排除当前去程车次）
                new Thread(() -> {
                    try {
                        List<Train> allTrains = getTerminalService().refreshTrainList();
                        Platform.runLater(() -> {
                            returnTrainCombo.getItems().clear();
                            for (Train t : allTrains) {
                                // 排除去程车次，避免无效往返票
                                if (!t.getTrainId().equals(train.getTrainId())) {
                                    returnTrainCombo.getItems().add(t.getTrainId());
                                }
                            }
                            if (!returnTrainCombo.getItems().isEmpty()) {
                                returnTrainCombo.getSelectionModel().select(0);
                            }
                        });
                    } catch (Exception e) {
                        Platform.runLater(() -> logMessage("加载返程车次失败: " + e.getMessage()));
                    }
                }).start();
            }
        });

        roundTripBox.getChildren().addAll(roundTripCheck, returnTrainLabel, returnTrainCombo);
        grid.add(roundTripBox, 0, 5, 2, 1); // 跨两列，第5行


        dialog.setResultConverter(btn -> {
            if (btn == okType) {
                PurchaseRequest req = new PurchaseRequest();
                req.setTerminalId(TerminalConfig.TERMINAL_ID);
                req.setTrainId(train.getTrainId());
                String tDate = train.getTravelDate();
                if(tDate == null || tDate.isEmpty()) tDate = LocalDate.now().toString();
                req.setTravelDate(tDate);
                req.setSeatType(seatCombo.getValue());
                req.setPassengerCount(spinner.getValue());

                // ✨ 将选中的测试模式塞入请求
                req.setTestMode(testModeCombo.getValue());

                // ✨【新增】往返票处理
                if (roundTripCheck.isSelected()) {
                    String returnTrainId = returnTrainCombo.getValue();
                    if (returnTrainId != null && !returnTrainId.trim().isEmpty()) {
                        req.setRoundTrip(true);
                        req.setReturnTrainId(returnTrainId);
                        // 返程席位类型默认同去程
                        req.setReturnSeatType(seatCombo.getValue());

                        System.out.println("🚄 [往返票] 去程: " + train.getTrainId() +
                                " → 返程: " + returnTrainId);

                        // ✨【死锁演示专用】在DEADLOCK模式下，添加特殊标记
                        if (testModeCombo.getValue() == TestMode.DEADLOCK) {
                            System.out.println("💀 [死锁演示] 往返票锁定顺序将被故意颠倒");
                        }
                    } else {
                        Platform.runLater(() -> {
                            showAlert(Alert.AlertType.WARNING, "提示", "请选择返程车次");
                        });
                        return null; // 阻止对话框关闭
                    }
                }

                // 收集选中的座位
                List<String> selectedSeats = seatButtons.stream()
                        .filter(ToggleButton::isSelected)
                        .map(b -> (String)b.getUserData())
                        .collect(Collectors.toList());

                if (!selectedSeats.isEmpty()) {
                    req.setSeatLabel(String.join(",", selectedSeats));
                }
                return req;
            }
            return null;
        });

        dialog.showAndWait().ifPresent(this::processPurchase);
    }


    /**
     * 根据席位类型动态更新座位布局
     */
    private void updateSeatLayout(HBox container, List<ToggleButton> buttons, String seatType, Spinner<Integer> spinner) {
        container.getChildren().clear();
        buttons.clear();

        // 定义不同席位的布局
        String[] layout;
        if (seatType.contains("商务")) {
            layout = new String[]{"A", "F"}; // 1+1 布局
        } else if (seatType.contains("一等")) {
            layout = new String[]{"A", "C", "D", "F"}; // 2+2 布局
        } else if (seatType.contains("卧")) {
            // 卧铺通常不支持选具体的号，这里可以隐藏选座或仅提供"下铺"等选项
            // 这里为了演示，假设不提供选座
            container.getChildren().add(new Label("该席位暂不支持在线选座"));
            return;
        } else {
            // 默认为二等座/无座等
            layout = new String[]{"A", "B", "C", "D", "F"}; // 3+2 布局
        }

        // 样式定义
        String baseStyle = "-fx-background-color: #f0f0f0; -fx-text-fill: #333; -fx-border-color: #ccc; -fx-border-radius: 4; -fx-background-radius: 4; -fx-font-weight: bold; -fx-cursor: hand;";
        String selectedStyle = "-fx-background-color: #ff9900; -fx-text-fill: white; -fx-border-color: #e68a00; -fx-border-radius: 4; -fx-background-radius: 4; -fx-font-weight: bold; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.2), 3, 0, 0, 1); -fx-cursor: hand;";

        for (String s : layout) {
            ToggleButton tb = new ToggleButton(s);
            tb.setPrefSize(45, 35);
            tb.setUserData(s);
            tb.setStyle(baseStyle); // 初始样式

            // 点击事件
            tb.setOnAction(e -> {
                long selectedCount = buttons.stream().filter(ToggleButton::isSelected).count();
                int maxSeats = spinner.getValue();

                if (selectedCount > maxSeats) {
                    tb.setSelected(false); // 取消当前点击
                    // 抖动效果或提示
                    Alert tip = new Alert(Alert.AlertType.WARNING, "选座数量不能超过乘车人数 (" + maxSeats + "人)");
                    tip.initOwner(container.getScene().getWindow());
                    tip.show();
                }

                // 更新所有按钮的颜色状态
                updateSeatButtonStyles(buttons);
            });

            // 如果是中间有过道，加一点间距 (模拟真实布局)
            if (s.equals("D") && !seatType.contains("商务")) { // 商务座通常不需额外间距
                HBox.setMargin(tb, new Insets(0, 0, 0, 15));
            }
            if (s.equals("C") && seatType.contains("一等")) {
                HBox.setMargin(tb, new Insets(0, 15, 0, 0));
            }

            buttons.add(tb);
            container.getChildren().add(tb);
        }
    }

    /**
     * 统一更新按钮颜色样式
     */
    private void updateSeatButtonStyles(List<ToggleButton> buttons) {
        String baseStyle = "-fx-background-color: #f0f0f0; -fx-text-fill: #333; -fx-border-color: #ccc; -fx-border-radius: 4; -fx-background-radius: 4; -fx-font-weight: bold; -fx-cursor: hand;";
        String selectedStyle = "-fx-background-color: #ff9900; -fx-text-fill: white; -fx-border-color: #e68a00; -fx-border-radius: 4; -fx-background-radius: 4; -fx-font-weight: bold; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.2), 3, 0, 0, 1); -fx-cursor: hand;";

        for (ToggleButton btn : buttons) {
            if (btn.isSelected()) {
                btn.setStyle(selectedStyle);
            } else {
                btn.setStyle(baseStyle);
            }
        }
    }

    private void processPurchase(PurchaseRequest req) {
        logMessage("正在发起购票请求...");
        new Thread(() -> {
            try {
                LockResult res = getTerminalService().lockTickets(req);
                Platform.runLater(() -> {
                    if (res.isSuccess()) showPaymentConfirmation(res);
                    else showAlert(Alert.AlertType.ERROR, "失败", res.getMessage());
                });
            } catch (Exception e) {
                Platform.runLater(() -> logMessage("异常: " + e.getMessage()));
            }
        }).start();
    }

    // ==================== 支付确认 (含倒计时) ====================

    private void showPaymentConfirmation(LockResult result) {
        final String orderId = result.getOrderId();
        final int duration = result.getLockDuration();
        final Timeline[] timelineRef = new Timeline[1];

        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("支付确认");
        dialog.setHeaderText("锁票成功！");
        dialog.initOwner(primaryStage);

        Label timerLabel = new Label();
        timerLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");

        VBox content = new VBox(10,
                new Label("订单号: " + orderId),
                new Label("请在 " + duration + " 秒内支付"),
                timerLabel
        );
        dialog.getDialogPane().setContent(content);

        ButtonType payBtn = new ButtonType("立即支付", ButtonBar.ButtonData.OK_DONE);
        ButtonType laterBtn = new ButtonType("稍后支付", ButtonBar.ButtonData.NO);
        ButtonType cancelBtn = new ButtonType("取消订单", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(payBtn, laterBtn, cancelBtn);

        final int[] remain = {duration};
        Timeline timeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            remain[0]--;
            timerLabel.setText("剩余时间: " + remain[0] + "秒");
            if (remain[0] <= 0) {
                dialog.close();
                if (timelineRef[0] != null) timelineRef[0].stop();
                handledTimeoutOrders.add(orderId);
                showOrderTimeoutAlert(orderId);
            }
        }));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
        timelineRef[0] = timeline;
        orderTimelines.put(orderId, timeline);

        dialog.setOnCloseRequest(e -> {
            if (timelineRef[0] != null) timelineRef[0].stop();
            orderTimelines.remove(orderId);
        });

        Button pBtn = (Button) dialog.getDialogPane().lookupButton(payBtn);
        pBtn.setOnAction(e -> {
            if (timelineRef[0] != null) timelineRef[0].stop();
            orderTimelines.remove(orderId);
            dialog.close();
            processImmediatePayment(orderId);
        });

        Button lBtn = (Button) dialog.getDialogPane().lookupButton(laterBtn);
        lBtn.setOnAction(e -> {
            if (timelineRef[0] != null) timelineRef[0].stop();
            orderTimelines.remove(orderId);
            dialog.close();
            logMessage("订单保留，请尽快支付");
        });

        Button cBtn = (Button) dialog.getDialogPane().lookupButton(cancelBtn);
        cBtn.setOnAction(e -> {
            if (timelineRef[0] != null) timelineRef[0].stop();
            orderTimelines.remove(orderId);
            dialog.close();
            cancelOrder(orderId);
        });

        dialog.showAndWait();
    }

    private void showOrderTimeoutAlert(String orderId) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("超时");
            alert.setContentText("订单 " + orderId + " 支付超时，已取消。");
            alert.showAndWait();
        });
    }

    private void processImmediatePayment(String orderId) {
        logMessage("正在支付...");
        new Thread(() -> {
            try {
                boolean success = getTerminalService().confirmPurchase(orderId);
                Platform.runLater(() -> {
                    if (success) {
                        showSuccessDialog(orderId);
                        refreshOrderListIfNeeded();
                    } else showAlert(Alert.AlertType.ERROR, "失败", "支付失败或超时");
                });
            } catch (Exception e) {
                Platform.runLater(() -> logMessage("支付异常: " + e.getMessage()));
            }
        }).start();
    }

    private void showSuccessDialog(String orderId) {
        new Thread(() -> {
            try {
                Order order = getTerminalService().queryOrderStatus(orderId);
                Platform.runLater(() -> {
                    Alert alert = new Alert(Alert.AlertType.INFORMATION);
                    alert.setTitle("购票成功");
                    alert.setHeaderText("出票成功！");

                    String seatInfo = (order != null && order.getSeatLocation() != null) ? order.getSeatLocation() : "分配中";
                    String content = String.format("订单号: %s\n车次: %s\n人数: %d\n\n=== 座位号 ===\n%s",
                            orderId, order.getRequest().getTrainId(), order.getRequest().getPassengerCount(), seatInfo);

                    alert.setContentText(content);
                    alert.showAndWait();
                });
            } catch (Exception e) {}
        }).start();
    }

    // ==================== 订单列表 (含座位列) ====================

    private void queryAllOrdersByUser() {
        logMessage("查询订单...");
        new Thread(() -> {
            try {
                List<Order> list = getTerminalService().getAllOrdersByTerminal(TerminalConfig.TERMINAL_ID);
                Platform.runLater(() -> showOrderList(list));
            } catch (Exception e) {
                Platform.runLater(() -> logMessage("查询失败: " + e.getMessage()));
            }
        }).start();
    }

    private void showOrderList(List<Order> list) {
        VBox box = new VBox(10);
        box.setStyle("-fx-background-color: white; -fx-padding: 20;");
        Label title = new Label("我的订单");
        title.setStyle("-fx-font-size: 18px; font-weight: bold;");

        TableView<Order> table = new TableView<>(FXCollections.observableArrayList(list));
        table.setPrefHeight(400);

        TableColumn<Order, String> idCol = new TableColumn<>("订单号");
        idCol.setCellValueFactory(new PropertyValueFactory<>("orderId"));

        TableColumn<Order, String> trainCol = new TableColumn<>("车次");
        trainCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRequest().getTrainId()));

        // 座位号列
        TableColumn<Order, String> seatCol = new TableColumn<>("座位号");
        seatCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedSeatInfo()));
        seatCol.setPrefWidth(150);

        // 【关键修改】状态列 - 显示中文
        TableColumn<Order, String> statusCol = new TableColumn<>("状态");
        statusCol.setCellValueFactory(cellData -> {
            Order order = cellData.getValue();
            // 获取订单状态的中文描述
            String statusDesc = order.getStatus().getDescription();
            return new SimpleStringProperty(statusDesc);
        });

        TableColumn<Order, Void> actionCol = new TableColumn<>("操作");
        actionCol.setCellFactory(col -> new TableCell<Order, Void>() {
            private final HBox btns = new HBox(5);
            private final Button detailBtn = new Button("详情");
            private final Button payBtn = new Button("支付");
            private final Button cancelBtn = new Button("取消");
            private final Button refundBtn = new Button("退票");
            {
                detailBtn.setStyle("-fx-background-color: #2196f3; -fx-text-fill: white;");
                payBtn.setStyle("-fx-background-color: #4caf50; -fx-text-fill: white;");
                cancelBtn.setStyle("-fx-background-color: #ff9800; -fx-text-fill: white;");
                refundBtn.setStyle("-fx-background-color: #f44336; -fx-text-fill: white;");

                detailBtn.setOnAction(e -> showOrderDetailsDialog(getTableView().getItems().get(getIndex())));
                payBtn.setOnAction(e -> processImmediatePayment(getTableView().getItems().get(getIndex()).getOrderId()));
                cancelBtn.setOnAction(e -> showCancelOrderConfirmation(getTableView().getItems().get(getIndex())));
                refundBtn.setOnAction(e -> processRefundApplication(getTableView().getItems().get(getIndex())));

                btns.getChildren().addAll(detailBtn, payBtn, cancelBtn, refundBtn);
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else {
                    Order order = getTableView().getItems().get(getIndex());
                    payBtn.setVisible(order.getStatus() == OrderStatus.PENDING_PAYMENT);
                    cancelBtn.setVisible(order.canBeCancelled());
                    refundBtn.setVisible(order.canBeRefunded());
                    setGraphic(btns);
                }
            }
        });

        table.getColumns().addAll(idCol, trainCol, seatCol, statusCol, actionCol);

        Button backBtn = new Button("返回");
        backBtn.setOnAction(e -> centerContent.getChildren().setAll(createWelcomePanel()));

        box.getChildren().addAll(title, table, backBtn);
        centerContent.getChildren().setAll(box);
    }

    private void showOrderDetailsDialog(Order order) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("订单详情");
        alert.setHeaderText("订单 " + order.getOrderId());

        // 【关键修改】使用中文状态描述
        String content = String.format("车次: %s\n座位: %s\n人数: %d\n金额: %.2f\n状态: %s",
                order.getRequest().getTrainId(),
                order.getFormattedSeatInfo(),
                order.getRequest().getPassengerCount(),
                order.getTotalAmount(),
                order.getStatus().getDescription());  // 使用中文描述

        alert.setContentText(content);
        alert.showAndWait();
    }

    private void showOrderQueryDialog() {
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("查询");
        dialog.setHeaderText("按订单号查询");
        dialog.showAndWait().ifPresent(id -> {
            new Thread(() -> {
                try {
                    Order o = getTerminalService().queryOrderStatus(id);
                    Platform.runLater(() -> {
                        if (o != null) showOrderDetailsDialog(o);
                        else showAlert(Alert.AlertType.WARNING, "无结果", "订单不存在");
                    });
                } catch(Exception e) {}
            }).start();
        });
    }

    private void showCancelOrderConfirmation(Order order) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setContentText("确认取消订单 " + order.getOrderId() + "?");
        if (alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) cancelOrder(order.getOrderId());
    }

    private void cancelOrder(String orderId) {
        new Thread(() -> {
            try {
                boolean ok = getTerminalService().cancelOrder(orderId);
                Platform.runLater(() -> {
                    if (ok) { logMessage("订单已取消"); refreshOrderListIfNeeded(); }
                    else logMessage("取消失败");
                });
            } catch(Exception e) { Platform.runLater(() -> logMessage("异常: " + e.getMessage())); }
        }).start();
    }

    private void showRefundDialog() {
        new Thread(() -> {
            try {
                List<Order> list = getTerminalService().getRefundableOrders();
                Platform.runLater(() -> {
                    if (list.isEmpty()) showAlert(Alert.AlertType.INFORMATION, "提示", "无相关订单");
                    else showRefundOrderSelection(list);
                });
            } catch(Exception e) { Platform.runLater(() -> logMessage("异常: " + e.getMessage())); }
        }).start();
    }

    private void showRefundOrderSelection(List<Order> list) {
        ChoiceDialog<Order> dialog = new ChoiceDialog<>(list.get(0), list);
        dialog.setTitle("退票");
        dialog.setHeaderText("选择退票订单");
        dialog.showAndWait().ifPresent(this::processRefundApplication);
    }

    /**
     * 处理退票申请 (已修复异常处理)
     */
    private void processRefundApplication(Order order) {
        if (order.getRequest().getSeatType().contains("商务")) {
            showAlert(Alert.AlertType.WARNING, "限制", "商务座请到窗口退票");
            return;
        }

        // 异步查询退票策略，避免卡住 UI
        new Thread(() -> {
            try {
                RefundPolicy policy = getTerminalService().queryRefundPolicy(order.getOrderId());
                Platform.runLater(() -> {
                    if (!policy.isAllowRefund()) {
                        showAlert(Alert.AlertType.WARNING, "提示", "不可退票");
                        return;
                    }
                    Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
                    confirm.setHeaderText("退票确认");
                    confirm.setContentText(String.format("扣费: %.2f, 退还: %.2f",
                            policy.calculateServiceFee(order.getTotalAmount()),
                            policy.calculateRefundAmount(order.getTotalAmount())));

                    if (confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
                        doRefund(order.getOrderId());
                    }
                });
            } catch (Exception e) {
                Platform.runLater(() -> showAlert(Alert.AlertType.ERROR, "错误", "查询策略失败: " + e.getMessage()));
            }
        }).start();
    }

    private void doRefund(String orderId) {
        new Thread(() -> {
            try {
                RefundResult res = getTerminalService().applyRefund(orderId, "用户申请");
                Platform.runLater(() -> {
                    if (res.isSuccess()) {
                        logMessage("退票申请提交成功");
                        refreshOrderListIfNeeded();
                    } else showAlert(Alert.AlertType.ERROR, "失败", res.getMessage());
                });
            } catch(Exception e) { Platform.runLater(() -> logMessage("退票异常: " + e.getMessage())); }
        }).start();
    }

    // ==================== 其他 ====================

    private void showSystemStatus() {
        try {
            TerminalStatus s = getTerminalService().getTerminalStatus();
            showAlert(Alert.AlertType.INFORMATION, "状态", "ID: " + s.getTerminalId() + "\n在线: " + s.isOnline());
        } catch(Exception e) {}
    }

    private void exitSystem() {
        getTerminalService().unregisterTerminal();
        Platform.exit();
        System.exit(0);
    }

    private void refreshOrderListIfNeeded() {
        if (centerContent.getChildren().size() > 0 && centerContent.getChildren().get(0) instanceof VBox) {
            VBox v = (VBox) centerContent.getChildren().get(0);
            if (!v.getChildren().isEmpty() && v.getChildren().get(0) instanceof Label && ((Label)v.getChildren().get(0)).getText().contains("我的订单")) {
                queryAllOrdersByUser();
            }
        }
    }

    private void registerTerminal() {
        logMessage("连接服务器...");
        new Thread(() -> {
            try {
                boolean ok = getTerminalService().registerTerminal();
                Platform.runLater(() -> {
                    if (ok) { statusLabel.setText("在线"); statusLabel.setStyle("-fx-text-fill: green;"); logMessage("✅ 连接成功"); }
                    else { statusLabel.setText("离线"); statusLabel.setStyle("-fx-text-fill: red;"); }
                });
            } catch(Exception e) { Platform.runLater(() -> logMessage("连接异常: " + e.getMessage())); }
        }).start();
    }

    private void logMessage(String msg) {
        Platform.runLater(() -> logTextArea.appendText("[" + LocalDateTime.now().format(timeFormatter) + "] " + msg + "\n"));
    }

    private void updateStatus(String msg, String color) {
        Platform.runLater(() -> { statusLabel.setText(msg); statusLabel.setStyle("-fx-text-fill: " + color + ";"); });
    }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        Platform.runLater(() -> { Alert a = new Alert(type); a.setTitle(title); a.setContentText(msg); a.showAndWait(); });
    }
}