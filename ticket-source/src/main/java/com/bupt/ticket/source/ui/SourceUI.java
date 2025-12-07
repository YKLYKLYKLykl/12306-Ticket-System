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

/**
 * 票源系统管理界面 - 修复弹窗内容不显示的问题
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
            // 获取服务实例，强转以便使用新特性（如果有）
            this.sourceService = TicketSourceSystem.getInstance().getSourceService();
        } catch (Exception e) {
            System.err.println("SourceService 初始化失败: " + e.getMessage());
        }

        primaryStage.setTitle("中国铁路票务系统 - 票源管理端");

        initRootLayout();
        initSidebar();
        initContentArea();
        initStatusBar();

        refreshData();

        // 设置窗口大小
        Scene scene = new Scene(rootLayout, 1400, 800);
        primaryStage.setScene(scene);
        primaryStage.show();

        // 启动后台刷新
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

        Button btnManage = createNavButton("🚄 车次管理");
        Button btnPublish = createNavButton("☁️ 批量发布");
        Button btnExit = createNavButton("🚪 退出系统");

        btnManage.setOnAction(e -> showTrainManagementView());
        btnPublish.setOnAction(e -> handleBatchPublish());
        btnExit.setOnAction(e -> System.exit(0));

        sidebar.getChildren().addAll(title, btnManage, btnPublish, new Region(), btnExit);
        VBox.setVgrow(sidebar.getChildren().get(3), Priority.ALWAYS);
        rootLayout.setLeft(sidebar);
    }

    private Button createNavButton(String text) {
        Button btn = new Button(text);
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setPrefHeight(45);
        btn.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left; -fx-cursor: hand;");
        btn.setOnMouseEntered(e -> btn.setStyle("-fx-background-color: #1890ff; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left;"));
        btn.setOnMouseExited(e -> btn.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-font-size: 14px; -fx-alignment: center-left;"));
        return btn;
    }

    // === 内容区域 ===
    private void initContentArea() {
        showTrainManagementView();
    }

    private void showTrainManagementView() {
        VBox content = new VBox(15);
        content.setPadding(new Insets(20));
        content.setStyle("-fx-background-color: white;");

        // 顶部工具栏
        HBox toolbar = new HBox(15);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        Button btnAdd = new Button("➕ 新建车次");
        btnAdd.setStyle("-fx-background-color: #52c41a; -fx-text-fill: white; -fx-font-weight: bold;");
        btnAdd.setOnAction(e -> showAddTrainDialog());

        Button btnRefresh = new Button("🔄 立即刷新");
        btnRefresh.setStyle("-fx-background-color: #1890ff; -fx-text-fill: white;");
        btnRefresh.setOnAction(e -> {
            if (sourceService != null) sourceService.fetchRealTimeDataFromCore();
            refreshData();
        });

        toolbar.getChildren().addAll(new Label("车次列表"), new Region(), btnAdd, btnRefresh);
        HBox.setHgrow(toolbar.getChildren().get(1), Priority.ALWAYS);

        // 表格初始化
        trainTable = new TableView<>();
        trainTable.setItems(trainData);
        trainTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        trainTable.setStyle("-fx-font-size: 13px;");

        // 1. 车次
        TableColumn<Train, String> colId = new TableColumn<>("车次");
        colId.setCellValueFactory(new PropertyValueFactory<>("trainId"));
        colId.setPrefWidth(80);

        // 2. 区间
        TableColumn<Train, String> colRoute = new TableColumn<>("区间");
        colRoute.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getFromStation() + " → " + cell.getValue().getToStation()));

        // 3. 日期
        TableColumn<Train, String> colDate = new TableColumn<>("日期");
        colDate.setCellValueFactory(cell -> {
            Train t = cell.getValue();
            String s = t.getTravelDate() != null ? t.getTravelDate() : "";
            String e = t.getArrivalDate() != null ? t.getArrivalDate() : s;
            return new SimpleStringProperty(s.equals(e) ? s : s + "\n" + e);
        });

        // 4. 时刻
        TableColumn<Train, String> colTime = new TableColumn<>("时刻");
        colTime.setCellValueFactory(cell -> new SimpleStringProperty(
                cell.getValue().getDepartureTime() + "\n" + cell.getValue().getArrivalTime()));

        // 5. 本地配额
        TableColumn<Train, String> colLocal = new TableColumn<>("发放配额 (Source)");
        colLocal.setCellValueFactory(cell -> new SimpleStringProperty(formatInventory(cell.getValue().getSeatInventory())));
        colLocal.setPrefWidth(220);
        colLocal.setStyle("-fx-text-fill: #666;");

        // 6. 实时余票
        TableColumn<Train, String> colRealTime = new TableColumn<>("实时余票 (Core)");
        colRealTime.setCellValueFactory(cell -> {
            Train rt = sourceService.getRealTimeTrainData(cell.getValue().getTrainId());
            return new SimpleStringProperty(rt != null ? formatInventory(rt.getSeatInventory()) : "等待同步...");
        });
        colRealTime.setPrefWidth(220);
        colRealTime.setStyle("-fx-text-fill: #1890ff; -fx-font-weight: bold;");

        // 7. 操作列
        TableColumn<Train, Void> colAction = new TableColumn<>("操作");
        colAction.setPrefWidth(120);
        colAction.setCellFactory(param -> new TableCell<>() {
            private final Button btnStock = new Button("库存调整");
            {
                btnStock.setStyle("-fx-background-color: #faad14; -fx-text-fill: white; -fx-font-size: 12px; -fx-font-weight: bold;");
                btnStock.setOnAction(e -> showStockManageDialog(getTableView().getItems().get(getIndex())));
            }
            @Override
            protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btnStock);
            }
        });

        trainTable.getColumns().addAll(colId, colRoute, colDate, colTime, colLocal, colRealTime, colAction);

        // 日志区
        logArea = new TextArea();
        logArea.setPrefHeight(120);
        logArea.setEditable(false);
        logArea.setStyle("-fx-font-family: 'Monospaced';");

        content.getChildren().addAll(toolbar, trainTable, new Label("系统日志:"), logArea);
        rootLayout.setCenter(content);
    }

    private String formatInventory(Map<String, Integer> inv) {
        if (inv == null) return "";
        return inv.toString().replace("{", "").replace("}", "").replace("=", ":");
    }

    // === 【关键修复】库存管理弹窗 ===
    private void showStockManageDialog(Train train) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("库存调整 - " + train.getTrainId());
        dialog.setHeaderText("增减席位库存 (范围: 0-200)");

        // 1. 设置 DialogPane 的固定大小，防止内容不显示
        dialog.getDialogPane().setMinWidth(500);
        dialog.getDialogPane().setMinHeight(300);

        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(20);
        grid.setPadding(new Insets(30));
        grid.setStyle("-fx-background-color: white;");

        // 2. 构造控件
        Label lblInfoTitle = new Label("车次信息:");
        Label lblInfo = new Label(train.getTrainName() + " (" + train.getFromStation() + "-" + train.getToStation() + ")");
        lblInfo.setStyle("-fx-font-weight: bold; -fx-text-fill: #1890ff;");

        Label lblType = new Label("选择席位:");
        ComboBox<String> cbType = new ComboBox<>();
        cbType.getItems().addAll("二等座", "一等座", "商务座", "软卧", "硬座");
        if (!train.getSeatInventory().isEmpty()) {
            cbType.setValue(train.getSeatInventory().keySet().iterator().next());
        } else {
            cbType.setValue("二等座");
        }

        Label lblCurrent = new Label("当前配额: -");
        Runnable updateLabel = () -> {
            int val = train.getSeatInventory().getOrDefault(cbType.getValue(), 0);
            lblCurrent.setText("当前配额: " + val);
        };
        cbType.setOnAction(e -> updateLabel.run());
        updateLabel.run(); // 初始化显示

        Label lblCount = new Label("调整数量:");
        TextField tfCount = new TextField();
        tfCount.setPromptText("请输入数量 (正整数)");

        // 3. 添加到 Grid (注意列和行索引)
        // add(Node, columnIndex, rowIndex)
        grid.add(lblInfoTitle, 0, 0);
        grid.add(lblInfo, 1, 0);

        grid.add(lblType, 0, 1);
        grid.add(cbType, 1, 1);
        grid.add(lblCurrent, 2, 1); // 显示在右侧

        grid.add(lblCount, 0, 2);
        grid.add(tfCount, 1, 2);

        dialog.getDialogPane().setContent(grid);

        // 4. 按钮
        ButtonType btnAdd = new ButtonType("➕ 增加", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnSub = new ButtonType("➖ 减少", ButtonBar.ButtonData.OK_DONE);
        ButtonType btnCancel = new ButtonType("取消", ButtonBar.ButtonData.CANCEL_CLOSE);
        dialog.getDialogPane().getButtonTypes().addAll(btnAdd, btnSub, btnCancel);

        // 5. 结果转换器
        dialog.setResultConverter(btn -> {
            if (btn == btnCancel) return null;

            String type = cbType.getValue();
            int count = 0;
            try {
                count = Integer.parseInt(tfCount.getText());
                if (count <= 0) throw new NumberFormatException();
            } catch(Exception e) {
                return null; // 输入无效不处理
            }

            int current = train.getSeatInventory().getOrDefault(type, 0);

            if (btn == btnAdd) {
                if (current + count > 200) {
                    showAlert("增加后将超过 200 张限制！");
                    return null;
                }
                if(sourceService.addTicketsToTrain(train.getTrainId(), type, count)) {
                    log("📈 加票成功: " + type + " +" + count);
                    refreshData();
                }
            } else if (btn == btnSub) {
                if (current - count < 0) {
                    showAlert("减少后将低于 0 张限制！");
                    return null;
                }
                if(sourceService.reduceTicketsFromTrain(train.getTrainId(), type, count)) {
                    log("📉 减票成功: " + type + " -" + count);
                    refreshData();
                }
            }
            return null;
        });

        // 6. 强制调整窗口大小以适应内容
        dialog.setResizable(true);
        dialog.showAndWait();
    }

    // === 新建车次弹窗 ===
    private void showAddTrainDialog() {
        Dialog<Train> dialog = new Dialog<>();
        dialog.setTitle("新建车次");
        dialog.setHeaderText("车次信息 (支持跨天/商务座)");
        dialog.getDialogPane().setMinWidth(500); // 确保宽度

        GridPane grid = new GridPane();
        grid.setHgap(10); grid.setVgap(15); grid.setPadding(new Insets(20));

        TextField tfId = new TextField("G1024");
        TextField tfFrom = new TextField("北京南");
        TextField tfTo = new TextField("上海虹桥");
        TextField tfDep = new TextField("08:00");
        TextField tfArr = new TextField("12:00");
        DatePicker dpDate = new DatePicker(LocalDate.now());
        DatePicker dpArrDate = new DatePicker(LocalDate.now());

        TextField tf2nd = new TextField("100");
        TextField tf1st = new TextField("50");
        TextField tfBiz = new TextField("10");

        grid.add(new Label("车次:"),0,0); grid.add(tfId,1,0);
        grid.add(new Label("区间:"),0,1); grid.add(tfFrom,1,1); grid.add(tfTo,2,1);
        grid.add(new Label("时间:"),0,2); grid.add(tfDep,1,2); grid.add(tfArr,2,2);
        grid.add(new Label("日期:"),0,3); grid.add(dpDate,1,3); grid.add(dpArrDate,2,3);

        grid.add(new Separator(), 0, 4, 3, 1);
        grid.add(new Label("二等座 (Max 200):"),0,5); grid.add(tf2nd,1,5);
        grid.add(new Label("一等座:"),0,6); grid.add(tf1st,1,6);
        grid.add(new Label("商务座:"),0,7); grid.add(tfBiz,1,7);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.setResultConverter(btn -> {
            if (btn == ButtonType.OK) {
                try {
                    int s2 = Integer.parseInt(tf2nd.getText());
                    int s1 = Integer.parseInt(tf1st.getText());
                    int sb = Integer.parseInt(tfBiz.getText());

                    if (s2 > 200 || s1 > 200 || sb > 200) return null; // 简单校验

                    Train t = new Train(tfId.getText(), tfId.getText(), tfFrom.getText(), tfTo.getText(),
                            tfDep.getText(), tfArr.getText(),
                            dpDate.getValue().toString(), dpArrDate.getValue().toString(),
                            "高铁", 0);

                    Map<String, Integer> inv = new HashMap<>();
                    inv.put("二等座", s2); inv.put("一等座", s1); inv.put("商务座", sb);
                    t.setSeatInventory(inv);
                    return t;
                } catch(Exception e) { return null; }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(t -> {
            if(sourceService.addNewTrain(t)) { refreshData(); log("✅ 新建成功"); }
            else showAlert("新建失败(可能超限)");
        });
    }

    // === 通用方法 ===

    private void handleBatchPublish() {
        sourceService.syncAllTrainsToCore();
        log("批量同步已发送");
    }

    private void refreshData() {
        if (sourceService != null) {
            trainData.setAll(sourceService.getAllTrains());
            if (trainTable != null) trainTable.refresh();
        }
    }

    private void initStatusBar() {
        HBox bar = new HBox(10); bar.setPadding(new Insets(5));
        statusLabel = new Label("初始化...");
        bar.getChildren().add(statusLabel);
        rootLayout.setBottom(bar);
    }

    private void startAutoRefresh() {
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(3000);
                    if (sourceService != null) sourceService.fetchRealTimeDataFromCore();
                    Platform.runLater(() -> {
                        if (sourceService != null) {
                            refreshData();
                            boolean con = sourceService.isConnectedToCore();
                            statusLabel.setText(con ? "✅ 在线" : "❌ 离线");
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