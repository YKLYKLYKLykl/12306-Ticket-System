package com.bupt.ticket.terminal.ui;

import com.bupt.ticket.terminal.api.TerminalServiceProxy;
import com.bupt.ticket.terminal.service.TerminalService;
import com.bupt.ticket.common.models.*;
import com.bupt.ticket.common.constants.OrderStatus;
import com.bupt.ticket.terminal.config.TerminalConfig;
import com.bupt.ticket.common.constants.TestMode;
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
 * 购票终端用户界面 - 最终完整修复版
 * 修复了 cancelOrder 方法缺失的问题
 */
public class TerminalFXUI extends javafx.application.Application {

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

    @Override
    public void start(Stage primaryStage) {
        this.primaryStage = primaryStage;

        // 1. 启动前弹出终端类型选择
        showTerminalTypeSelectionDialog();

        // 2. 设置标题
        String typeDesc = TerminalConfig.getTerminalType().getDescription();
        String termId = TerminalConfig.getDynamicTerminalId();
        this.primaryStage.setTitle("中国铁路购票系统 - " + typeDesc + " [" + termId + "]");

        initRootLayout();
        show12306Layout();
        registerTerminal();
    }

    private void showTerminalTypeSelectionDialog() {
        List<String> choices = Arrays.stream(TerminalConfig.TerminalType.values())
                .map(TerminalConfig.TerminalType::getDescription)
                .collect(Collectors.toList());

        String defaultChoice = TerminalConfig.getTerminalType().getDescription();

        ChoiceDialog<String> dialog = new ChoiceDialog<>(defaultChoice, choices);
        dialog.setTitle("终端初始化");
        dialog.setHeaderText("请选择当前终端的运行身份");
        dialog.setContentText("终端类型:");

        Optional<String> result = dialog.showAndWait();
        result.ifPresent(selectedDesc -> {
            for (TerminalConfig.TerminalType type : TerminalConfig.TerminalType.values()) {
                if (type.getDescription().equals(selectedDesc)) {
                    TerminalConfig.setTerminalType(type);
                    System.out.println("✅ 切换终端类型为: " + type.getDescription());
                    break;
                }
            }
        });
    }

    @Override
    public void stop() {
        cleanup();
    }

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

        HBox statusBar = new HBox(10);
        statusBar.setPadding(new Insets(8));
        statusBar.setStyle("-fx-background-color: #f8f9fa; -fx-border-color: #dee2e6; -fx-border-width: 1 0 0 0;");

        statusLabel = new Label("初始化...");
        statusLabel.setStyle("-fx-text-fill: orange; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Label typeLabel = new Label("当前环境: " + TerminalConfig.getTerminalType().getDescription());
        typeLabel.setStyle("-fx-text-fill: #1890ff; -fx-font-weight: bold;");

        Label info = new Label(" | ID: " + TerminalConfig.getDynamicTerminalId());

        statusBar.getChildren().addAll(new Label("系统状态:"), statusLabel, spacer, typeLabel, info);
        rootLayout.setTop(statusBar);

        VBox logBox = new VBox(5);
        logBox.setPadding(new Insets(5));
        logTextArea = new TextArea();
        logTextArea.setPrefHeight(120);
        logTextArea.setEditable(false);
        logBox.getChildren().addAll(new Label("操作日志:"), logTextArea);
        rootLayout.setBottom(logBox);

        Scene scene = new Scene(rootLayout);
        try { scene.getStylesheets().add(getClass().getResource("/styles/terminal.css").toExternalForm()); } catch(Exception e) {}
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
        btn.setPrefHeight(45);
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
        Label sub = new Label("当前终端: " + TerminalConfig.getTerminalType().getDescription());
        sub.setStyle("-fx-font-size: 16px; -fx-text-fill: #666;");
        box.getChildren().addAll(title, sub);
        return box;
    }

    // ==================== 业务逻辑：车票预订 ====================

    private void showTicketQueryAndBookPanel() {
        VBox mainPanel = new VBox(15);
        mainPanel.setStyle("-fx-background-color: white; -fx-padding: 20;");

        Label title = new Label("车票预订");
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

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

        TableColumn<Train, String> dateCol = new TableColumn<>("日期");
        dateCol.setCellValueFactory(cell -> {
            Train t = cell.getValue();
            String start = t.getTravelDate() != null ? t.getTravelDate() : "";
            String end = t.getArrivalDate() != null ? t.getArrivalDate() : start;
            if (start.equals(end)) {
                return new SimpleStringProperty(start);
            } else {
                return new SimpleStringProperty(start + "\n" + end);
            }
        });
        dateCol.setPrefWidth(90);

        TableColumn<Train, String> timeCol = new TableColumn<>("时间");
        timeCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDepartureTime() + "\n" + d.getValue().getArrivalTime()));

        TableColumn<Train, String> seatCol = new TableColumn<>("余票");
        seatCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getSeatInventory().toString()));

        TableColumn<Train, Void> actionCol = new TableColumn<>("操作");
        actionCol.setCellFactory(col -> new TableCell<Train, Void>() {
            private final Button btn = new Button("预订");
            {
                btn.setStyle("-fx-background-color: #ff9900; -fx-text-fill: white; -fx-font-weight: bold;");
                btn.setOnAction(e -> showQuickBookDialog(getTableView().getItems().get(getIndex())));
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btn);
            }
        });

        table.getColumns().addAll(idCol, routeCol, dateCol, timeCol, seatCol, actionCol);
        resultBox.getChildren().add(table);
    }

    // --- 选座弹窗 ---
    private void showQuickBookDialog(Train train) {
        Dialog<PurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle("车票预订");
        dialog.setHeaderText("预订 " + train.getTrainId());
        dialog.initOwner(primaryStage);
        dialog.setResizable(true);
        dialog.getDialogPane().setMinWidth(480);

        GridPane grid = new GridPane();
        grid.setHgap(15); grid.setVgap(15); grid.setPadding(new Insets(20));
        grid.setStyle("-fx-background-color: white;");

        // 显示日期
        String dateStr = train.getTravelDate();
        if (train.getArrivalDate() != null && !train.getArrivalDate().equals(dateStr)) {
            dateStr += " ~ " + train.getArrivalDate();
        }
        Label info = new Label(train.getTrainId() + " (" + train.getFromStation() + "-" + train.getToStation() + ") " + dateStr);
        info.setStyle("-fx-font-weight: bold; -fx-text-fill: #1e88e5; -fx-font-size: 14px;");
        grid.add(new Label("车次信息:"), 0, 0); grid.add(info, 1, 0);

        ComboBox<String> seatCombo = new ComboBox<>();
        Spinner<Integer> spinner = new Spinner<>(1, 5, 1);
        HBox seatBox = new HBox(10);
        List<ToggleButton> seatButtons = new ArrayList<>();

        train.getSeatInventory().forEach((k, v) -> { if(v > 0) seatCombo.getItems().add(k); });
        if(seatCombo.getItems().isEmpty()) seatCombo.getItems().add("无票");

        seatCombo.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) updateSeatLayout(seatBox, seatButtons, newVal, spinner);
        });
        seatCombo.getSelectionModel().select(0);

        grid.add(new Label("席位类型:"), 0, 1); grid.add(seatCombo, 1, 1);

        Label seatTitle = new Label("在线选座:");
        seatTitle.setStyle("-fx-font-weight: bold;");
        grid.add(seatTitle, 0, 2);

        VBox seatContainer = new VBox(8);
        Label tipLabel = new Label("* 橙色为已选，数量不能超过乘车人数");
        tipLabel.setStyle("-fx-text-fill: #888; -fx-font-size: 11px;");
        seatContainer.getChildren().addAll(seatBox, tipLabel);
        grid.add(seatContainer, 1, 2);

        spinner.valueProperty().addListener((obs, oldVal, newVal) -> {
            long selectedCount = seatButtons.stream().filter(ToggleButton::isSelected).count();
            if (selectedCount > newVal) {
                seatButtons.forEach(b -> b.setSelected(false));
                updateSeatButtonStyles(seatButtons);
            }
        });

        grid.add(new Label("乘车人数:"), 0, 3); grid.add(spinner, 1, 3);

        ComboBox<TestMode> testModeCombo = new ComboBox<>();
        testModeCombo.getItems().addAll(TestMode.values());
        testModeCombo.setValue(TestMode.NORMAL);
        Label modeLabel = new Label("测试模式:");
        modeLabel.setStyle("-fx-text-fill: #d32f2f; -fx-font-weight: bold;");
        grid.add(modeLabel, 0, 4); grid.add(testModeCombo, 1, 4);

        dialog.getDialogPane().setContent(grid);
        ButtonType okType = new ButtonType("提交订单", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(okType, ButtonType.CANCEL);

        // 往返票选择
        HBox roundTripBox = new HBox(10);
        CheckBox roundTripCheck = new CheckBox("购买往返票");
        Label returnTrainLabel = new Label("返程车次:");
        ComboBox<String> returnTrainCombo = new ComboBox<>();
        returnTrainLabel.setVisible(false);
        returnTrainCombo.setVisible(false);

        roundTripCheck.selectedProperty().addListener((obs, oldVal, newVal) -> {
            returnTrainLabel.setVisible(newVal);
            returnTrainCombo.setVisible(newVal);
            if (newVal) {
                new Thread(() -> {
                    try {
                        List<Train> allTrains = getTerminalService().refreshTrainList();
                        Platform.runLater(() -> {
                            returnTrainCombo.getItems().clear();
                            for (Train t : allTrains) {
                                if (!t.getTrainId().equals(train.getTrainId())) returnTrainCombo.getItems().add(t.getTrainId());
                            }
                            if (!returnTrainCombo.getItems().isEmpty()) returnTrainCombo.getSelectionModel().select(0);
                        });
                    } catch (Exception e) {}
                }).start();
            }
        });

        roundTripBox.getChildren().addAll(roundTripCheck, returnTrainLabel, returnTrainCombo);
        grid.add(roundTripBox, 0, 5, 2, 1);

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
                req.setTestMode(testModeCombo.getValue());

                if (roundTripCheck.isSelected()) {
                    String returnTrainId = returnTrainCombo.getValue();
                    if (returnTrainId != null && !returnTrainId.trim().isEmpty()) {
                        req.setRoundTrip(true);
                        req.setReturnTrainId(returnTrainId);
                        req.setReturnSeatType(seatCombo.getValue());
                    } else {
                        Platform.runLater(() -> showAlert(Alert.AlertType.WARNING, "提示", "请选择返程车次"));
                        return null;
                    }
                }

                List<String> selectedSeats = seatButtons.stream()
                        .filter(ToggleButton::isSelected)
                        .map(b -> (String)b.getUserData())
                        .collect(Collectors.toList());
                if (!selectedSeats.isEmpty()) req.setSeatLabel(String.join(",", selectedSeats));
                return req;
            }
            return null;
        });

        dialog.showAndWait().ifPresent(this::processPurchase);
    }

    private void updateSeatLayout(HBox container, List<ToggleButton> buttons, String seatType, Spinner<Integer> spinner) {
        container.getChildren().clear();
        buttons.clear();
        String[] layout;
        if (seatType.contains("商务")) layout = new String[]{"A", "F"};
        else if (seatType.contains("一等")) layout = new String[]{"A", "C", "D", "F"};
        else if (seatType.contains("卧")) { container.getChildren().add(new Label("该席位暂不支持在线选座")); return; }
        else layout = new String[]{"A", "B", "C", "D", "F"};

        String baseStyle = "-fx-background-color: #f0f0f0; -fx-text-fill: #333; -fx-border-color: #ccc; -fx-border-radius: 4; -fx-font-weight: bold; -fx-cursor: hand;";

        for (String s : layout) {
            ToggleButton tb = new ToggleButton(s);
            tb.setPrefSize(45, 35);
            tb.setUserData(s);
            tb.setStyle(baseStyle);
            tb.setOnAction(e -> {
                long selectedCount = buttons.stream().filter(ToggleButton::isSelected).count();
                if (selectedCount > spinner.getValue()) {
                    tb.setSelected(false);
                    Alert tip = new Alert(Alert.AlertType.WARNING, "选座数量不能超过乘车人数 (" + spinner.getValue() + "人)");
                    tip.initOwner(container.getScene().getWindow());
                    tip.show();
                }
                updateSeatButtonStyles(buttons);
            });
            if (s.equals("D") && !seatType.contains("商务")) HBox.setMargin(tb, new Insets(0, 0, 0, 15));
            if (s.equals("C") && seatType.contains("一等")) HBox.setMargin(tb, new Insets(0, 15, 0, 0));
            buttons.add(tb);
            container.getChildren().add(tb);
        }
    }

    private void updateSeatButtonStyles(List<ToggleButton> buttons) {
        String baseStyle = "-fx-background-color: #f0f0f0; -fx-text-fill: #333; -fx-border-color: #ccc; -fx-border-radius: 4; -fx-font-weight: bold; -fx-cursor: hand;";
        String selectedStyle = "-fx-background-color: #ff9900; -fx-text-fill: white; -fx-border-color: #e68a00; -fx-border-radius: 4; -fx-font-weight: bold; -fx-effect: dropshadow(three-pass-box, rgba(0,0,0,0.2), 3, 0, 0, 1); -fx-cursor: hand;";
        for (ToggleButton btn : buttons) btn.setStyle(btn.isSelected() ? selectedStyle : baseStyle);
    }

    private void processPurchase(PurchaseRequest req) {
        logMessage("正在请求锁票...");
        new Thread(() -> {
            try {
                LockResult res = getTerminalService().lockTickets(req);
                Platform.runLater(() -> {
                    if (res.isSuccess()) showPaymentConfirmation(res);
                    else showAlert(Alert.AlertType.ERROR, "失败", res.getMessage());
                });
            } catch (Exception e) { Platform.runLater(() -> logMessage("异常: " + e.getMessage())); }
        }).start();
    }

    // ==================== 支付确认 (含倒计时) ====================

    private void showPaymentConfirmation(LockResult result) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("支付确认");
        alert.setHeaderText("锁票成功");
        alert.setContentText("请在 " + result.getLockDuration() + " 秒内完成支付\n订单号: " + result.getOrderId());

        // 强制宽高
        alert.getDialogPane().setMinWidth(450);
        alert.getDialogPane().setMinHeight(250);
        alert.setResizable(true);
        Stage stage = (Stage) alert.getDialogPane().getScene().getWindow();
        stage.setAlwaysOnTop(true);

        Label timerLabel = new Label();
        timerLabel.setStyle("-fx-text-fill: red; -fx-font-weight: bold;");

        VBox content = new VBox(10,
                new Label("订单号: " + result.getOrderId()),
                new Label("请在 " + result.getLockDuration() + " 秒内完成支付"),
                timerLabel
        );
        alert.getDialogPane().setContent(content);

        ButtonType payBtn = new ButtonType("立即支付", ButtonBar.ButtonData.OK_DONE);
        ButtonType laterBtn = new ButtonType("稍后支付", ButtonBar.ButtonData.NO);
        ButtonType cancelBtn = new ButtonType("取消订单", ButtonBar.ButtonData.CANCEL_CLOSE);
        alert.getButtonTypes().setAll(payBtn, laterBtn, cancelBtn);

        final Timeline[] timelineRef = new Timeline[1];
        final int[] remain = {result.getLockDuration()};
        Timeline timeline = new Timeline(new KeyFrame(Duration.seconds(1), e -> {
            remain[0]--;
            timerLabel.setText("剩余时间: " + remain[0] + "秒");
            if (remain[0] <= 0) {
                alert.close();
                if (timelineRef[0] != null) timelineRef[0].stop();
                handledTimeoutOrders.add(result.getOrderId());
                showOrderTimeoutAlert(result.getOrderId());
            }
        }));
        timeline.setCycleCount(Timeline.INDEFINITE);
        timeline.play();
        timelineRef[0] = timeline;
        orderTimelines.put(result.getOrderId(), timeline);

        alert.setOnHidden(e -> {
            if (timelineRef[0] != null) timelineRef[0].stop();
            orderTimelines.remove(result.getOrderId());
        });

        alert.showAndWait().ifPresent(btn -> {
            if (btn == payBtn) processImmediatePayment(result.getOrderId());
            else if (btn == laterBtn) logMessage("订单保留，请尽快支付");
            else if (btn == cancelBtn) cancelOrder(result.getOrderId());
        });
    }

    private void showOrderTimeoutAlert(String orderId) {
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("超时");
            alert.setContentText("订单 " + orderId + " 支付超时，已取消。");
            alert.showAndWait();
            refreshOrderListIfNeeded();
        });
    }

    private void processImmediatePayment(String orderId) {
        logMessage("支付中...");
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
                    alert.setContentText("订单号: " + orderId + "\n座位: " + seatInfo);
                    alert.showAndWait();
                });
            } catch (Exception e) {}
        }).start();
    }

    // ==================== 订单列表 ====================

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
        box.setPadding(new Insets(20));
        box.setStyle("-fx-background-color: white;");
        Label title = new Label("我的订单");
        title.setStyle("-fx-font-size: 18px; font-weight: bold;");

        TableView<Order> table = new TableView<>(FXCollections.observableArrayList(list));
        table.setPrefHeight(400);

        TableColumn<Order, String> idCol = new TableColumn<>("订单号");
        idCol.setCellValueFactory(new PropertyValueFactory<>("orderId"));
        TableColumn<Order, String> trainCol = new TableColumn<>("车次");
        trainCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRequest().getTrainId()));
        TableColumn<Order, String> seatCol = new TableColumn<>("座位");
        seatCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getFormattedSeatInfo()));

        TableColumn<Order, String> statusCol = new TableColumn<>("状态");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStatus().getDescription()));

        TableColumn<Order, Void> actionCol = new TableColumn<>("操作");
        actionCol.setCellFactory(col -> new TableCell<Order, Void>() {
            Button refundBtn = new Button("退票");
            Button cancelBtn = new Button("取消");
            HBox pane = new HBox(5, cancelBtn, refundBtn);
            {
                refundBtn.setStyle("-fx-background-color: #f44336; -fx-text-fill: white;");
                refundBtn.setOnAction(e -> processRefundApplication(getTableView().getItems().get(getIndex())));

                cancelBtn.setStyle("-fx-background-color: #ff9800; -fx-text-fill: white;");
                cancelBtn.setOnAction(e -> showCancelOrderConfirmation(getTableView().getItems().get(getIndex())));
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                if (empty) setGraphic(null);
                else {
                    Order o = getTableView().getItems().get(getIndex());
                    refundBtn.setVisible(o.getStatus() == OrderStatus.PAID);
                    cancelBtn.setVisible(o.getStatus() == OrderStatus.PENDING_PAYMENT);
                    setGraphic(pane);
                }
            }
        });

        table.getColumns().addAll(idCol, trainCol, seatCol, statusCol, actionCol);

        Button backBtn = new Button("返回");
        backBtn.setOnAction(e -> centerContent.getChildren().setAll(createWelcomePanel()));

        box.getChildren().addAll(title, table, backBtn);
        centerContent.getChildren().setAll(box);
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
        dialog.setHeaderText("选择订单");
        dialog.showAndWait().ifPresent(this::processRefundApplication);
    }

    private void processRefundApplication(Order order) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION, "确认退票吗?");
        if (confirm.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            new Thread(() -> {
                try {
                    RefundResult res = getTerminalService().applyRefund(order.getOrderId(), "用户申请");
                    Platform.runLater(() -> {
                        if (res.isSuccess()) { logMessage("退票成功"); queryAllOrdersByUser(); }
                        else showAlert(Alert.AlertType.ERROR, "失败", res.getMessage());
                    });
                } catch(Exception e) { Platform.runLater(() -> logMessage("异常: " + e.getMessage())); }
            }).start();
        }
    }

    // 【修复】补全 cancelOrder 相关方法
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

    // ==================== 其他 ====================

    private void showOrderDetailsDialog(Order order) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("订单详情");
        alert.setHeaderText("订单 " + order.getOrderId());
        String content = String.format("车次: %s\n座位: %s\n人数: %d\n金额: %.2f\n状态: %s",
                order.getRequest().getTrainId(),
                order.getFormattedSeatInfo(),
                order.getRequest().getPassengerCount(),
                order.getTotalAmount(),
                order.getStatus().getDescription());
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

    private void showSystemStatus() {
        try {
            TerminalStatus s = getTerminalService().getTerminalStatus();
            showAlert(Alert.AlertType.INFORMATION, "状态", "ID: " + s.getTerminalId() + "\nOnline: " + s.isOnline());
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
                    if (ok) { statusLabel.setText("在线"); statusLabel.setStyle("-fx-text-fill: green;"); }
                    else { statusLabel.setText("离线"); statusLabel.setStyle("-fx-text-fill: red;"); }
                });
            } catch(Exception e) { Platform.runLater(() -> logMessage("连接异常: " + e.getMessage())); }
        }).start();
    }

    private void logMessage(String msg) {
        Platform.runLater(() -> logTextArea.appendText("[" + LocalDateTime.now().format(timeFormatter) + "] " + msg + "\n"));
    }

    private void showAlert(Alert.AlertType type, String title, String msg) {
        Platform.runLater(() -> { Alert a = new Alert(type); a.setTitle(title); a.setContentText(msg); a.showAndWait(); });
    }
}