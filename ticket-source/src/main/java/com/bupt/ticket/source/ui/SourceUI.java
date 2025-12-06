package com.bupt.ticket.source.ui;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.source.TicketSourceSystem;
import com.bupt.ticket.source.service.SourceService;
import javafx.application.Application;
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
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.stage.Stage;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * 票源系统管理界面 - 修复弹窗显示问题版
 */
public class SourceUI extends Application {

    private SourceService sourceService;
    private BorderPane rootLayout;
    private TableView<Train> trainTable;
    private ObservableList<Train> trainData = FXCollections.observableArrayList();
    private Label statusLabel;
    private TextArea logArea;
    private final DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss");

    @Override
    public void start(Stage primaryStage) {
        try {
            this.sourceService = TicketSourceSystem.getInstance().getSourceService();
        } catch (Exception e) {}

        primaryStage.setTitle("中国铁路票务系统 - 票源管理端");

        initRootLayout();
        initSidebar();
        initContentArea();
        initStatusBar();

        refreshData();

        Scene scene = new Scene(rootLayout, 1366, 768);
        primaryStage.setScene(scene);
        primaryStage.show();

        startAutoRefresh();
    }

    private void initRootLayout() {
        rootLayout = new BorderPane();
        rootLayout.setStyle("-fx-background-color: #f0f2f5;");
    }

    // === 左侧导航 ===
    private void initSidebar() {
        VBox sidebar = new VBox(10);
        sidebar.setPrefWidth(220);
        sidebar.setStyle("-fx-background-color: #001529; -fx-padding: 20;");

        Label title = new Label("票源控制台");
        title.setTextFill(Color.WHITE);
        title.setFont(Font.font("Microsoft YaHei", FontWeight.BOLD, 20));
        title.setPadding(new Insets(0, 0, 30, 0));

        Button btnManage = createNavButton("🚄 车次管理", true);
        Button btnPublish = createNavButton("☁️ 批量发布", false);
        Button btnExit = createNavButton("🚪 退出系统", false);

        btnManage.setOnAction(e -> showTrainManagementView());
        btnPublish.setOnAction(e -> handleBatchPublish());
        btnExit.setOnAction(e -> System.exit(0));

        sidebar.getChildren().addAll(title, btnManage, btnPublish, new Region(), btnExit);
        VBox.setVgrow(sidebar.getChildren().get(3), Priority.ALWAYS);
        rootLayout.setLeft(sidebar);
    }

    private Button createNavButton(String text, boolean active) {
        Button btn = new Button(text);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(45);
        String style = "-fx-background-color: " + (active ? "#1890ff" : "transparent") + "; " +
                "-fx-text-fill: " + (active ? "white" : "#a6adb4") + "; " +
                "-fx-font-size: 14px; -fx-alignment: center-left; -fx-cursor: hand;";
        btn.setStyle(style);

        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #1890ff; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left;"));
        btn.setOnMouseExited(e -> btn.setStyle(style));
        return btn;
    }

    // === 内容区 ===
    private void initContentArea() {
        showTrainManagementView();
    }

    private void showTrainManagementView() {
        VBox content = new VBox(15);
        content.setPadding(new Insets(20));
        content.setStyle("-fx-background-color: white;");

        HBox toolbar = new HBox(15);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        Label lblTitle = new Label("车次列表");
        lblTitle.setFont(Font.font(18));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button btnAdd = new Button("➕ 新建车次");
        btnAdd.setStyle("-fx-background-color: #52c41a; -fx-text-fill: white; -fx-font-weight: bold;");
        btnAdd.setOnAction(e -> showAddTrainDialog());

        Button btnRefresh = new Button("🔄 刷新数据");
        btnRefresh.setOnAction(e -> refreshData());

        toolbar.getChildren().addAll(lblTitle, spacer, btnAdd, btnRefresh);

        // 表格
        trainTable = new TableView<>();
        trainTable.setItems(trainData);
        trainTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        trainTable.setStyle("-fx-font-size: 13px;");

        TableColumn<Train, String> colId = new TableColumn<>("车次");
        colId.setCellValueFactory(new PropertyValueFactory<>("trainId"));
        colId.setPrefWidth(80);

        TableColumn<Train, String> colRoute = new TableColumn<>("区间");
        colRoute.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getFromStation() + " → " + cell.getValue().getToStation()));

        TableColumn<Train, String> colDate = new TableColumn<>("日期信息");
        colDate.setCellValueFactory(cell -> {
            Train t = cell.getValue();
            String start = t.getTravelDate() != null ? t.getTravelDate() : "未定";
            String end = t.getArrivalDate() != null ? t.getArrivalDate() : start;
            if (start.equals(end)) return new SimpleStringProperty(start);
            else return new SimpleStringProperty(start + "\n" + end);
        });
        colDate.setPrefWidth(120);

        TableColumn<Train, String> colTime = new TableColumn<>("时刻");
        colTime.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getDepartureTime() + "\n" + cell.getValue().getArrivalTime()));
        colTime.setPrefWidth(100);

        TableColumn<Train, String> colInv = new TableColumn<>("余票详情");
        colInv.setCellValueFactory(cell -> {
            Map<String, Integer> inv = cell.getValue().getSeatInventory();
            return new SimpleStringProperty(inv.toString().replace("{", "").replace("}", "").replace("=", ": "));
        });
        colInv.setPrefWidth(300);

        // 操作列
        TableColumn<Train, Void> colAction = new TableColumn<>("操作");
        colAction.setPrefWidth(180);
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnStock = new Button("库存调整");
            private final Button btnSync = new Button("同步");
            private final HBox pane = new HBox(5, btnStock, btnSync);

            {
                btnStock.setStyle("-fx-background-color: #1890ff; -fx-text-fill: white; -fx-font-size: 12px;");
                btnSync.setStyle("-fx-background-color: #faad14; -fx-text-fill: white; -fx-font-size: 12px;");
                pane.setAlignment(Pos.CENTER);

                btnStock.setOnAction(event -> {
                    Train train = getTableView().getItems().get(getIndex());
                    showStockManageDialog(train);
                });

                btnSync.setOnAction(event -> {
                    Train train = getTableView().getItems().get(getIndex());
                    sourceService.syncTrainInfoToCore(train);
                    log("手动同步: " + train.getTrainId());
                });
            }

            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : pane);
            }
        });

        trainTable.getColumns().addAll(colId, colRoute, colDate, colTime, colInv, colAction);

        logArea = new TextArea();
        logArea.setPrefHeight(120);
        logArea.setEditable(false);
        logArea.setStyle("-fx-font-family: 'Consolas', 'Monospaced';");

        content.getChildren().addAll(toolbar, trainTable, new Label("系统日志:"), logArea);
        rootLayout.setCenter(content);
    }

    // === 3. 核心修复：库存调整弹窗 ===

    private void showStockManageDialog(Train train) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("库存调整 - " + train.getTrainId());
        dialog.setHeaderText("增减席位库存"); // 增加标题提示

        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(15);
        grid.setPadding(new Insets(20));
        // 增加最小宽度，防止挤压
        grid.setMinWidth(400);

        // 显示车次信息
        Label lblInfo = new Label(train.getTrainName() + " (" + train.getFromStation() + "-" + train.getToStation() + ")");
        lblInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #1890ff;");

        // 席位选择
        ComboBox<String> cbType = new ComboBox<>();
        cbType.getItems().addAll("二等座", "一等座", "商务座", "硬座", "软卧");

        // 【新增】实时显示当前余票的标签
        Label lblCurrentStock = new Label("当前余票: -");
        lblCurrentStock.setStyle("-fx-text-fill: #666;");

        // 当选择席位改变时，更新余票显示
        cbType.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) {
                int count = train.getSeatInventory().getOrDefault(newVal, 0);
                lblCurrentStock.setText("当前余票: " + count + " 张");
            }
        });

        // 默认选中第一个
        if (!train.getSeatInventory().isEmpty()) {
            cbType.setValue(train.getSeatInventory().keySet().iterator().next());
        } else {
            cbType.setValue("二等座");
        }

        // 数量输入框
        TextField tfCount = new TextField();
        tfCount.setPromptText("请输入调整数量 (例如: 10)");
        tfCount.setPrefWidth(150);

        // 布局
        grid.add(new Label("车次信息:"), 0, 0);
        grid.add(lblInfo, 1, 0);

        grid.add(new Label("选择席位:"), 0, 1);
        grid.add(cbType, 1, 1);
        grid.add(lblCurrentStock, 2, 1); // 放在右侧提示

        grid.add(new Label("调整数量:"), 0, 2);
        grid.add(tfCount, 1, 2);

        dialog.getDialogPane().setContent(grid);

        // 按钮
        ButtonType btnAdd = new ButtonType("➕ 增加库存", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnReduce = new ButtonType("➖ 减少库存", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(btnAdd, btnReduce, ButtonType.CANCEL);

        dialog.setResultConverter(btn -> {
            String type = cbType.getValue();
            int count = 0;
            try {
                count = Integer.parseInt(tfCount.getText());
            } catch(Exception e) {
                return null; // 输入非数字时不处理
            }

            if (btn == btnAdd) {
                if(sourceService.addTicketsToTrain(train.getTrainId(), type, count)) {
                    log("📈 加票成功: " + type + " +" + count);
                    refreshData();
                } else log("❌ 加票失败");
            } else if (btn == btnReduce) {
                if(sourceService.reduceTicketsFromTrain(train.getTrainId(), type, count)) {
                    log("📉 减票成功: " + type + " -" + count);
                    refreshData();
                } else {
                    showAlert("减票失败，可能是余额不足");
                }
            }
            return null;
        });

        dialog.showAndWait();
    }

    private void showAddTrainDialog() {
        Dialog<Train> dialog = new Dialog<>();
        dialog.setTitle("新建车次");
        dialog.setHeaderText("车次信息");

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(10); grid.setPadding(new Insets(20));

        TextField tfId = new TextField("G666");
        TextField tfFrom = new TextField("北京南");
        TextField tfTo = new TextField("上海虹桥");
        TextField tfDep = new TextField("08:00");
        TextField tfArr = new TextField("12:00");
        DatePicker dpDate = new DatePicker(LocalDate.now());
        DatePicker dpArrDate = new DatePicker(LocalDate.now());

        TextField tf2nd = new TextField("200");
        TextField tf1st = new TextField("50");
        TextField tfBiz = new TextField("10");

        grid.add(new Label("车次:"), 0, 0); grid.add(tfId, 1, 0);
        grid.add(new Label("出发:"), 0, 1); grid.add(tfFrom, 1, 1);
        grid.add(new Label("到达:"), 2, 1); grid.add(tfTo, 3, 1);
        grid.add(new Label("发时:"), 0, 2); grid.add(tfDep, 1, 2);
        grid.add(new Label("到时:"), 2, 2); grid.add(tfArr, 3, 2);
        grid.add(new Label("发期:"), 0, 3); grid.add(dpDate, 1, 3);
        grid.add(new Label("到期:"), 2, 3); grid.add(dpArrDate, 3, 3);

        grid.add(new Separator(), 0, 4, 4, 1);
        grid.add(new Label("二等座:"), 0, 5); grid.add(tf2nd, 1, 5);
        grid.add(new Label("一等座:"), 2, 5); grid.add(tf1st, 3, 5);
        grid.add(new Label("商务座:"), 0, 6); grid.add(tfBiz, 1, 6);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.setResultConverter(btn -> {
            if (btn == ButtonType.OK) {
                try {
                    Train t = new Train(
                            tfId.getText(), tfId.getText(), tfFrom.getText(), tfTo.getText(),
                            tfDep.getText(), tfArr.getText(),
                            dpDate.getValue().toString(), dpArrDate.getValue().toString(),
                            "高铁", 0
                    );
                    t.setBasePrice(500.0);
                    Map<String, Integer> inv = new HashMap<>();
                    inv.put("二等座", Integer.parseInt(tf2nd.getText()));
                    inv.put("一等座", Integer.parseInt(tf1st.getText()));
                    inv.put("商务座", Integer.parseInt(tfBiz.getText()));
                    t.setSeatInventory(inv);
                    return t;
                } catch (Exception e) { return null; }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(t -> {
            if (sourceService.addNewTrain(t)) {
                log("✅ 新建车次成功: " + t.getTrainId());
                refreshData();
            }
        });
    }

    private void refreshData() {
        if (sourceService != null) {
            trainData.setAll(sourceService.getAllTrains());
            if (trainTable != null) trainTable.refresh();
        }
    }

    private void handleBatchPublish() {
        if (sourceService.syncAllTrainsToCore()) {
            log("✅ 批量发布成功");
            showAlert("所有车次已同步至核心系统");
        } else {
            log("❌ 发布失败，请检查连接");
            showAlert("同步失败");
        }
    }

    private void initStatusBar() {
        HBox bar = new HBox(10);
        bar.setPadding(new Insets(5));
        statusLabel = new Label("初始化...");
        bar.getChildren().add(statusLabel);
        rootLayout.setBottom(bar);
    }

    private void startAutoRefresh() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(3000);
                    Platform.runLater(() -> {
                        if (sourceService != null) {
                            boolean con = sourceService.isConnectedToCore();
                            statusLabel.setText(con ? "✅ 已连接核心系统" : "❌ 未连接 (离线)");
                            statusLabel.setStyle("-fx-text-fill: " + (con ? "green" : "red"));
                        }
                    });
                } catch (Exception e) {}
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void log(String msg) {
        Platform.runLater(() -> logArea.appendText("[" + LocalDateTime.now().format(timeFormatter) + "] " + msg + "\n"));
    }

    private void showAlert(String msg) {
        Alert a = new Alert(Alert.AlertType.INFORMATION);
        a.setContentText(msg);
        a.showAndWait();
    }
}