package com.bupt.ticket.source.ui;

import com.bupt.ticket.common.models.Train;
import com.bupt.ticket.source.TicketSourceSystem;
import com.bupt.ticket.source.service.SourceService;
import com.bupt.ticket.source.service.SourceServiceImpl;
import com.bupt.ticket.source.socket.SourceServiceSocketAdapter;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class SourceUI extends Application {
    private SourceService sourceService;
    private ScheduledExecutorService uiUpdateExecutor;

    // UI组件
    private ListView<Train> trainListView;
    private ObservableList<Train> trainList;
    private TextArea statusTextArea;
    private Label statusLabel;

    // 车次管理组件
    private TextField trainIdField;
    private TextField trainNameField;
    private TextField fromStationField;
    private TextField toStationField;
    private TextField departureTimeField;
    private TextField arrivalTimeField;
    private TextField basePriceField;
    private TextField travelDateField;
    private TextField trainTypeField;
    private TextField totalSeatsField;

    // 票务管理组件
    private ComboBox<String> seatTypeComboBox;
    private TextField ticketCountField;

    // 用于保存当前选中的车次
    private AtomicReference<Train> selectedTrain = new AtomicReference<>();

    // 标记是否正在编辑输入框
    private boolean isEditing = false;

    @Override
    public void init() throws Exception {
        // 🔧 修复：直接获取单例，不需要复杂等待逻辑
        this.sourceService = TicketSourceSystem.getInstance().getSourceService();

        if (this.sourceService != null) {
            System.out.println("✅ UI成功获取SourceService实例");
        } else {
            System.out.println("❌ UI无法获取SourceService实例");
            // 创建独立的服务实例作为降级
            System.out.println("🔄 创建降级服务实例...");
            SourceServiceSocketAdapter socketAdapter = new SourceServiceSocketAdapter();
            this.sourceService = new SourceServiceImpl(socketAdapter);
            socketAdapter.setSourceService(this.sourceService);
            socketAdapter.start();
            this.sourceService.loadInitialData();
            System.out.println("✅ 降级服务实例创建完成");
        }
    }

    @Override
    public void start(Stage primaryStage) {
        try {
            initializeUI(primaryStage);
            startUIUpdates();

            // 🔧 修复：移除重复的数据加载
            // 原代码（有问题）：
            // refreshTrainList(); // 这会触发重复加载
            // updateStatus();

            // 修复代码：直接使用已加载的数据
            if (sourceService != null) {
                refreshTrainList();
                updateStatus();
            }
        } catch (Exception e) {
            e.printStackTrace();
            showAlert("错误", "界面初始化失败: " + e.getMessage());
        }
    }

    private void initializeUI(Stage primaryStage) {
        primaryStage.setTitle("票源管理系统 - 进程0");

        // 创建主布局
        BorderPane mainLayout = new BorderPane();
        mainLayout.setPadding(new Insets(10));

        // 顶部状态栏
        statusLabel = new Label("系统状态: 初始化中...");
        HBox statusBar = new HBox(statusLabel);
        statusBar.setPadding(new Insets(5));
        mainLayout.setTop(statusBar);

        // 中心区域 - 车次列表和详细信息
        SplitPane centerSplit = new SplitPane();
        centerSplit.getItems().addAll(createTrainListPanel(), createDetailPanel());
        mainLayout.setCenter(centerSplit);

        // 底部 - 操作面板和状态信息
        VBox bottomPanel = new VBox(10);
        bottomPanel.getChildren().addAll(createActionPanel(), createStatusPanel());
        mainLayout.setBottom(bottomPanel);

        Scene scene = new Scene(mainLayout, 1200, 800);
        primaryStage.setScene(scene);
        primaryStage.show();

        // 设置关闭事件
        primaryStage.setOnCloseRequest(e -> {
            stopUIUpdates();
            if (sourceService != null) {
                sourceService.saveCurrentData();
            }
        });
    }

    private VBox createTrainListPanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(10));

        Label titleLabel = new Label("车次列表");
        titleLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        trainList = FXCollections.observableArrayList();
        trainListView = new ListView<>(trainList);
        trainListView.setPrefHeight(500);

        // 列表单元格工厂，自定义显示格式
        trainListView.setCellFactory(lv -> new ListCell<Train>() {
            @Override
            protected void updateItem(Train train, boolean empty) {
                super.updateItem(train, empty);
                if (empty || train == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(String.format("%s | %s → %s | %s | 余票:%d",
                            train.getTrainId(),
                            train.getFromStation(),
                            train.getToStation(),
                            train.getDepartureTime(),
                            train.getTotalAvailableTickets()));

                    // 根据余票状态设置颜色
                    if (train.getTotalAvailableTickets() == 0) {
                        setStyle("-fx-text-fill: red;");
                    } else if (train.getTotalAvailableTickets() < 10) {
                        setStyle("-fx-text-fill: orange;");
                    } else {
                        setStyle("-fx-text-fill: green;");
                    }
                }
            }
        });

        // 刷新按钮
        Button refreshButton = new Button("手动刷新列表");
        refreshButton.setOnAction(e -> {
            if (sourceService != null) {
                // 🔧 修复：不要重复调用loadInitialData，只需刷新显示
                refreshTrainList();
                showAlert("成功", "列表刷新完成");
            } else {
                showAlert("错误", "服务未初始化");
            }
        });

        panel.getChildren().addAll(titleLabel, trainListView, refreshButton);
        return panel;
    }

    private VBox createDetailPanel() {
        VBox panel = new VBox(10);
        panel.setPadding(new Insets(10));

        Label titleLabel = new Label("车次详细信息");
        titleLabel.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        // 车次基本信息表单
        GridPane formGrid = new GridPane();
        formGrid.setHgap(10);
        formGrid.setVgap(10);
        formGrid.setPadding(new Insets(10));

        // 表单字段
        int row = 0;
        formGrid.add(new Label("车次号:"), 0, row);
        trainIdField = new TextField();
        trainIdField.setPrefWidth(200);
        formGrid.add(trainIdField, 1, row++);

        formGrid.add(new Label("车次名称:"), 0, row);
        trainNameField = new TextField();
        formGrid.add(trainNameField, 1, row++);

        formGrid.add(new Label("始发站:"), 0, row);
        fromStationField = new TextField();
        formGrid.add(fromStationField, 1, row++);

        formGrid.add(new Label("终到站:"), 0, row);
        toStationField = new TextField();
        formGrid.add(toStationField, 1, row++);

        formGrid.add(new Label("发车时间:"), 0, row);
        departureTimeField = new TextField();
        departureTimeField.setPromptText("HH:mm");
        formGrid.add(departureTimeField, 1, row++);

        formGrid.add(new Label("到达时间:"), 0, row);
        arrivalTimeField = new TextField();
        arrivalTimeField.setPromptText("HH:mm");
        formGrid.add(arrivalTimeField, 1, row++);

        formGrid.add(new Label("乘车日期:"), 0, row);
        travelDateField = new TextField();
        travelDateField.setPromptText("yyyy-MM-dd");
        formGrid.add(travelDateField, 1, row++);

        formGrid.add(new Label("列车类型:"), 0, row);
        trainTypeField = new TextField();
        trainTypeField.setPromptText("高铁/动车等");
        formGrid.add(trainTypeField, 1, row++);

        formGrid.add(new Label("基准票价:"), 0, row);
        basePriceField = new TextField();
        basePriceField.setPromptText("元");
        formGrid.add(basePriceField, 1, row++);

        formGrid.add(new Label("总座位数:"), 0, row);
        totalSeatsField = new TextField();
        totalSeatsField.setEditable(false);
        formGrid.add(totalSeatsField, 1, row++);

        // 库存显示
        Label inventoryLabel = new Label("当前库存:");
        inventoryLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold;");

        GridPane inventoryGrid = new GridPane();
        inventoryGrid.setHgap(10);
        inventoryGrid.setVgap(5);
        inventoryGrid.setPadding(new Insets(5));

        // 票务管理部分
        Label ticketLabel = new Label("票务管理");
        ticketLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold;");

        HBox ticketManagement = new HBox(10);
        seatTypeComboBox = new ComboBox<>();
        seatTypeComboBox.getItems().addAll("二等座", "一等座", "商务座");
        seatTypeComboBox.setValue("二等座");

        ticketCountField = new TextField();
        ticketCountField.setPromptText("票数");
        ticketCountField.setPrefWidth(80);

        // 添加输入框焦点监听
        addFocusListeners();

        Button addTicketsButton = new Button("增加票数");
        addTicketsButton.setOnAction(e -> addTicketsToSelectedTrain());

        Button setTicketsButton = new Button("设置票数");
        setTicketsButton.setOnAction(e -> setTicketsForSelectedTrain());

        Button reduceTicketsButton = new Button("减少票数");
        reduceTicketsButton.setOnAction(e -> reduceTicketsFromSelectedTrain());

        ticketManagement.getChildren().addAll(
                new Label("席位类型:"), seatTypeComboBox,
                new Label("票数:"), ticketCountField,
                addTicketsButton, setTicketsButton, reduceTicketsButton
        );

        // 车次操作按钮
        HBox actionButtons = new HBox(10);
        Button addButton = new Button("新增车次");
        addButton.setOnAction(e -> addNewTrain());

        Button updateButton = new Button("更新车次");
        updateButton.setOnAction(e -> updateSelectedTrain());

        Button deleteButton = new Button("删除车次");
        deleteButton.setOnAction(e -> deleteSelectedTrain());

        Button syncButton = new Button("同步到核心");
        syncButton.setOnAction(e -> syncSelectedTrain());

        Button clearButton = new Button("清空表单");
        clearButton.setOnAction(e -> clearForm());

        // 添加立即保存按钮
        Button saveButton = new Button("立即保存");
        saveButton.setStyle("-fx-background-color: #4CAF50; -fx-text-fill: white;");
        saveButton.setOnAction(e -> saveData());

        actionButtons.getChildren().addAll(addButton, updateButton, deleteButton, syncButton, clearButton, saveButton);

        panel.getChildren().addAll(
                titleLabel, formGrid,
                inventoryLabel, inventoryGrid,
                ticketLabel, ticketManagement,
                actionButtons
        );

        // 监听列表选择事件
        trainListView.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldValue, newValue) -> {
                    selectedTrain.set(newValue);
                    displayTrainDetails(newValue, inventoryGrid);
                }
        );

        return panel;
    }

    /**
     * 为输入框添加焦点监听，防止自动刷新时丢失输入内容
     */
    private void addFocusListeners() {
        // 票数输入框焦点监听
        ticketCountField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        // 其他输入框焦点监听
        trainIdField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        trainNameField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        fromStationField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        toStationField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        departureTimeField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        arrivalTimeField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        travelDateField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        trainTypeField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });

        basePriceField.focusedProperty().addListener((observable, oldValue, newValue) -> {
            isEditing = newValue;
        });
    }

    private HBox createActionPanel() {
        HBox panel = new HBox(10);
        panel.setPadding(new Insets(10));

        Button loadDataButton = new Button("加载数据");
        loadDataButton.setOnAction(e -> {
            if (sourceService != null) {
                sourceService.loadInitialData();
                refreshTrainList();
                showAlert("成功", "数据加载完成");
            } else {
                showAlert("错误", "服务未初始化");
            }
        });

        Button saveDataButton = new Button("保存数据");
        saveDataButton.setOnAction(e -> saveData());

        Button syncAllButton = new Button("同步所有车次");
        syncAllButton.setOnAction(e -> {
            if (sourceService != null) {
                if (sourceService.syncAllTrainsToCore()) {
                    showAlert("成功", "所有车次同步完成");
                } else {
                    showAlert("错误", "部分车次同步失败");
                }
            } else {
                showAlert("错误", "服务未初始化");
            }
        });

        Button statusButton = new Button("检查状态");
        statusButton.setOnAction(e -> updateStatus());

        // 添加禁用自动刷新按钮
        CheckBox autoRefreshCheckBox = new CheckBox("启用自动刷新");
        autoRefreshCheckBox.setSelected(true);
        autoRefreshCheckBox.selectedProperty().addListener((observable, oldValue, newValue) -> {
            if (newValue) {
                startUIUpdates();
            } else {
                stopUIUpdates();
            }
        });

        panel.getChildren().addAll(loadDataButton, saveDataButton, syncAllButton, statusButton, autoRefreshCheckBox);
        return panel;
    }

    private VBox createStatusPanel() {
        VBox panel = new VBox(5);
        panel.setPadding(new Insets(10));

        Label titleLabel = new Label("系统状态信息");
        titleLabel.setStyle("-fx-font-size: 12px; -fx-font-weight: bold;");

        statusTextArea = new TextArea();
        statusTextArea.setPrefHeight(100);
        statusTextArea.setEditable(false);

        panel.getChildren().addAll(titleLabel, statusTextArea);
        return panel;
    }

    /**
     * 保存数据方法
     */
    private void saveData() {
        if (sourceService != null) {
            sourceService.saveCurrentData();
            showAlert("成功", "数据保存完成");
        } else {
            showAlert("错误", "服务未初始化");
        }
    }

    private void refreshTrainList() {
        if (sourceService != null) {
            // 保存当前选中的车次
            Train currentSelected = selectedTrain.get();
            String selectedTrainId = currentSelected != null ? currentSelected.getTrainId() : null;

            trainList.clear();
            trainList.addAll(sourceService.getAllTrains());

            // 尝试恢复选中的车次
            if (selectedTrainId != null) {
                for (Train train : trainList) {
                    if (train.getTrainId().equals(selectedTrainId)) {
                        trainListView.getSelectionModel().select(train);
                        selectedTrain.set(train);
                        break;
                    }
                }
            }
        }
    }

    private void displayTrainDetails(Train train, GridPane inventoryGrid) {
        if (train == null) {
            clearForm();
            inventoryGrid.getChildren().clear();
            return;
        }

        // 只有在没有编辑时才更新表单内容
        if (!isEditing) {
            trainIdField.setText(train.getTrainId());
            trainNameField.setText(train.getTrainName());
            fromStationField.setText(train.getFromStation());
            toStationField.setText(train.getToStation());
            departureTimeField.setText(train.getDepartureTime());
            arrivalTimeField.setText(train.getArrivalTime());
            travelDateField.setText(train.getTravelDate());
            trainTypeField.setText(train.getTrainType());
            basePriceField.setText(String.valueOf(train.getBasePrice()));
            totalSeatsField.setText(String.valueOf(train.getTotalSeats()));

            // 显示库存信息
            inventoryGrid.getChildren().clear();
            Map<String, Integer> inventory = train.getSeatInventory();
            if (inventory != null) {
                int row = 0;
                for (Map.Entry<String, Integer> entry : inventory.entrySet()) {
                    inventoryGrid.add(new Label(entry.getKey() + ":"), 0, row);
                    inventoryGrid.add(new Label(String.valueOf(entry.getValue()) + " 张"), 1, row);
                    row++;
                }
            }
        }
    }

    private void clearForm() {
        trainIdField.clear();
        trainNameField.clear();
        fromStationField.clear();
        toStationField.clear();
        departureTimeField.clear();
        arrivalTimeField.clear();
        travelDateField.clear();
        trainTypeField.clear();
        basePriceField.clear();
        totalSeatsField.clear();
        ticketCountField.clear();
        selectedTrain.set(null);
    }

    private void addNewTrain() {
        try {
            if (sourceService == null) {
                showAlert("错误", "服务未初始化");
                return;
            }

            Train train = new Train();
            train.setTrainId(trainIdField.getText());
            train.setTrainName(trainNameField.getText());
            train.setFromStation(fromStationField.getText());
            train.setToStation(toStationField.getText());
            train.setDepartureTime(departureTimeField.getText());
            train.setArrivalTime(arrivalTimeField.getText());
            train.setTravelDate(travelDateField.getText());
            train.setTrainType(trainTypeField.getText());
            train.setBasePrice(Double.parseDouble(basePriceField.getText()));

            // 设置初始库存
            Map<String, Integer> inventory = new HashMap<>();
            inventory.put("二等座", 0);
            inventory.put("一等座", 0);
            inventory.put("商务座", 0);
            train.setSeatInventory(inventory);

            if (sourceService.addNewTrain(train)) {
                showAlert("成功", "新增车次成功");
                // 立即保存数据
                sourceService.saveCurrentData();
                refreshTrainList();
                // 选中新添加的车次
                trainListView.getSelectionModel().select(train);
                selectedTrain.set(train);
            } else {
                showAlert("错误", "新增车次失败，可能车次已存在");
            }
        } catch (Exception e) {
            showAlert("错误", "输入数据无效: " + e.getMessage());
        }
    }

    private void updateSelectedTrain() {
        Train selected = selectedTrain.get();
        if (selected == null) {
            showAlert("错误", "请先选择一个车次");
            return;
        }

        if (sourceService == null) {
            showAlert("错误", "服务未初始化");
            return;
        }

        try {
            selected.setTrainName(trainNameField.getText());
            selected.setFromStation(fromStationField.getText());
            selected.setToStation(toStationField.getText());
            selected.setDepartureTime(departureTimeField.getText());
            selected.setArrivalTime(arrivalTimeField.getText());
            selected.setTravelDate(travelDateField.getText());
            selected.setTrainType(trainTypeField.getText());
            selected.setBasePrice(Double.parseDouble(basePriceField.getText()));

            if (sourceService.updateTrain(selected)) {
                showAlert("成功", "更新车次成功");
                // 立即保存数据
                sourceService.saveCurrentData();
                refreshTrainList();
            } else {
                showAlert("错误", "更新车次失败");
            }
        } catch (Exception e) {
            showAlert("错误", "输入数据无效: " + e.getMessage());
        }
    }

    private void deleteSelectedTrain() {
        Train selected = selectedTrain.get();
        if (selected == null) {
            showAlert("错误", "请先选择一个车次");
            return;
        }

        if (sourceService == null) {
            showAlert("错误", "服务未初始化");
            return;
        }

        Alert confirmAlert = new Alert(Alert.AlertType.CONFIRMATION);
        confirmAlert.setTitle("确认删除");
        confirmAlert.setHeaderText(null);
        confirmAlert.setContentText("确定要删除车次 " + selected.getTrainId() + " 吗？");

        if (confirmAlert.showAndWait().get() == ButtonType.OK) {
            if (sourceService.deleteTrain(selected.getTrainId())) {
                showAlert("成功", "删除车次成功");
                // 立即保存数据
                sourceService.saveCurrentData();
                refreshTrainList();
                clearForm();
            } else {
                showAlert("错误", "删除车次失败");
            }
        }
    }

    private void addTicketsToSelectedTrain() {
        Train selected = selectedTrain.get();
        if (selected == null) {
            showAlert("错误", "请先选择一个车次");
            return;
        }

        if (sourceService == null) {
            showAlert("错误", "服务未初始化");
            return;
        }

        try {
            String seatType = seatTypeComboBox.getValue();
            int count = Integer.parseInt(ticketCountField.getText());

            if (count <= 0) {
                showAlert("错误", "票数必须大于0");
                return;
            }

            if (sourceService.addTicketsToTrain(selected.getTrainId(), seatType, count)) {
                showAlert("成功", "增加票数成功");
                // 立即保存数据
                sourceService.saveCurrentData();
                refreshTrainList();
                ticketCountField.clear(); // 操作成功后清空输入框
            } else {
                showAlert("错误", "增加票数失败");
            }
        } catch (NumberFormatException e) {
            showAlert("错误", "请输入有效的票数");
        }
    }

    private void setTicketsForSelectedTrain() {
        Train selected = selectedTrain.get();
        if (selected == null) {
            showAlert("错误", "请先选择一个车次");
            return;
        }

        if (sourceService == null) {
            showAlert("错误", "服务未初始化");
            return;
        }

        try {
            String seatType = seatTypeComboBox.getValue();
            int count = Integer.parseInt(ticketCountField.getText());

            if (count < 0) {
                showAlert("错误", "票数不能为负数");
                return;
            }

            if (sourceService.setTicketsForTrain(selected.getTrainId(), seatType, count)) {
                showAlert("成功", "设置票数成功");
                // 立即保存数据
                sourceService.saveCurrentData();
                refreshTrainList();
                ticketCountField.clear(); // 操作成功后清空输入框
            } else {
                showAlert("错误", "设置票数失败");
            }
        } catch (NumberFormatException e) {
            showAlert("错误", "请输入有效的票数");
        }
    }

    private void reduceTicketsFromSelectedTrain() {
        Train selected = selectedTrain.get();
        if (selected == null) {
            showAlert("错误", "请先选择一个车次");
            return;
        }

        if (sourceService == null) {
            showAlert("错误", "服务未初始化");
            return;
        }

        try {
            String seatType = seatTypeComboBox.getValue();
            int count = Integer.parseInt(ticketCountField.getText());

            if (count <= 0) {
                showAlert("错误", "减少的票数必须大于0");
                return;
            }

            if (sourceService.reduceTicketsFromTrain(selected.getTrainId(), seatType, count)) {
                showAlert("成功", "减少票数成功");
                // 立即保存数据
                sourceService.saveCurrentData();
                refreshTrainList();
                ticketCountField.clear(); // 操作成功后清空输入框
            } else {
                showAlert("错误", "减少票数失败，可能余票不足");
            }
        } catch (NumberFormatException e) {
            showAlert("错误", "请输入有效的票数");
        }
    }

    private void syncSelectedTrain() {
        Train selected = selectedTrain.get();
        if (selected == null) {
            showAlert("错误", "请先选择一个车次");
            return;
        }

        if (sourceService == null) {
            showAlert("错误", "服务未初始化");
            return;
        }

        if (sourceService.syncTrainInfoToCore(selected)) {
            showAlert("成功", "同步车次信息成功");
        } else {
            showAlert("错误", "同步车次信息失败，请检查网络连接");
        }
    }

    private void updateStatus() {
        if (sourceService != null) {
            String status = sourceService.getSystemStatus();
            statusTextArea.setText("状态更新时间: " + java.time.LocalDateTime.now() + "\n" + status);
        } else {
            statusTextArea.setText("服务未初始化");
        }
    }

    private void startUIUpdates() {
        if (uiUpdateExecutor != null && !uiUpdateExecutor.isShutdown()) {
            return; // 已经在运行
        }

        uiUpdateExecutor = Executors.newSingleThreadScheduledExecutor();
        uiUpdateExecutor.scheduleAtFixedRate(() -> {
            Platform.runLater(() -> {
                // 只有在没有编辑时才刷新界面
                if (!isEditing) {
                    refreshTrainListWithoutResettingSelection();
                    updateStatus();
                    if (sourceService != null) {
                        statusLabel.setText("系统状态: " + sourceService.getSystemStatus());
                    } else {
                        statusLabel.setText("系统状态: 服务未初始化");
                    }
                }
            });
        }, 0, 10, TimeUnit.SECONDS); // 改为10秒更新一次，减少干扰
    }

    /**
     * 刷新列表但不重置选择状态
     */
    private void refreshTrainListWithoutResettingSelection() {
        if (sourceService != null) {
            Train currentSelected = selectedTrain.get();
            String selectedTrainId = currentSelected != null ? currentSelected.getTrainId() : null;

            trainList.clear();
            trainList.addAll(sourceService.getAllTrains());

            // 如果之前有选中的车次，尝试恢复选择状态
            if (selectedTrainId != null) {
                for (Train train : trainList) {
                    if (train.getTrainId().equals(selectedTrainId)) {
                        trainListView.getSelectionModel().select(train);
                        selectedTrain.set(train);
                        break;
                    }
                }
            }
        }
    }

    private void stopUIUpdates() {
        if (uiUpdateExecutor != null) {
            uiUpdateExecutor.shutdown();
        }
    }

    private void showAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    @Override
    public void stop() {
        stopUIUpdates();
    }
}