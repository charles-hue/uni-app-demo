package com.uniapp.client.ui;

import com.uniapp.client.net.Session;
import com.uniapp.common.message.Message;
import com.uniapp.common.message.MessageType;
import com.uniapp.common.model.AuditEntry;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

// The Audit tab, for the manager (VIEW_AUDIT): the latest entries of the audit log, newest first.
// The log is read-only here. Nothing in the application can edit or delete an entry.
public class AuditTab extends VBox {

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm:ss").withZone(ZoneId.systemDefault());

    private final TableView<AuditEntry> table = new TableView<>();
    private final Label statusLabel = new Label("");

    public AuditTab() {
        setSpacing(12);
        setPadding(new Insets(14));

        Button refreshButton = new Button("Refresh");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(e -> refresh());

        HBox bar = new HBox(10, refreshButton, statusLabel);
        bar.setAlignment(Pos.CENTER_LEFT);

        table.setPlaceholder(new Label("Nothing logged yet."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<AuditEntry, String> timeCol = new TableColumn<>("Time");
        timeCol.setCellValueFactory(d -> new SimpleStringProperty(
                FORMAT.format(Instant.ofEpochMilli(d.getValue().getTime()))));

        TableColumn<AuditEntry, String> actorCol = new TableColumn<>("Who");
        actorCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getActor()));

        TableColumn<AuditEntry, String> actionCol = new TableColumn<>("Action");
        actionCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getAction()));

        TableColumn<AuditEntry, String> targetCol = new TableColumn<>("Account");
        targetCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getTarget()));

        TableColumn<AuditEntry, String> detailCol = new TableColumn<>("Detail");
        detailCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getDetail()));

        table.getColumns().addAll(List.of(timeCol, actorCol, actionCol, targetCol, detailCol));
        VBox.setVgrow(table, Priority.ALWAYS);

        getChildren().addAll(bar, table);
        refresh();
    }

    // Called when the tab is opened.
    public void refresh() {
        setStatus("Loading...", false);

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(MessageType.GET_AUDIT, null));

                Platform.runLater(() -> {
                    if (reply.getType() == MessageType.AUDIT_LIST) {
                        @SuppressWarnings("unchecked")
                        List<AuditEntry> entries = (List<AuditEntry>) reply.getPayload();
                        table.setItems(FXCollections.observableArrayList(entries));
                        setStatus("Showing the latest " + entries.size() + " entries.", false);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> setStatus("Cannot reach the server.", true));
            }
        }).start();
    }

    private void setStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.getStyleClass().remove("muted");
        if (error) {
            statusLabel.setStyle("-fx-text-fill: #e5484d;");
        } else {
            statusLabel.setStyle("");
            statusLabel.getStyleClass().add("muted");
        }
    }
}