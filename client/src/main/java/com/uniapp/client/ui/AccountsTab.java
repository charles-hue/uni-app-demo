package com.uniapp.client.ui;

import com.uniapp.client.net.Session;
import com.uniapp.common.message.HireStaffRequest;
import com.uniapp.common.message.Message;
import com.uniapp.common.message.MessageType;
import com.uniapp.common.message.RegisterStudentRequest;
import com.uniapp.common.message.SetActiveRequest;
import com.uniapp.common.model.AccountSummary;
import com.uniapp.common.model.Catalog;
import com.uniapp.common.model.Role;
import com.uniapp.common.model.TemporaryCredentials;
import com.uniapp.common.model.UserInfo;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.io.Serializable;
import java.util.List;
import java.util.function.Consumer;

// The Accounts tab, for counsellors and the manager.
//  - Register student: needs REGISTER_STUDENTS
//  - Hire staff: needs MANAGE_STAFF
//  - Reset password, Deactivate / Reactivate: on any account the server lets you manage
// Hiding buttons here is only a convenience. The server decides who may act on whom, on every request.
public class AccountsTab extends VBox {

    private final TableView<AccountSummary> table = new TableView<>();
    private final Label statusLabel = new Label("");
    private final Button resetButton = new Button("Reset password");
    private final Button toggleButton = new Button("Deactivate");

    public AccountsTab() {
        setSpacing(12);
        setPadding(new Insets(14));

        UserInfo me = Session.user;

        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);

        if (me.hasPermission("REGISTER_STUDENTS")) {
            Button register = new Button("Register student");
            register.getStyleClass().add("go");
            register.setOnAction(e -> showRegisterDialog());
            bar.getChildren().add(register);
        }
        if (me.hasPermission("MANAGE_STAFF")) {
            Button hire = new Button("Hire staff");
            hire.getStyleClass().add("go");
            hire.setOnAction(e -> showHireDialog());
            bar.getChildren().add(hire);
        }

        resetButton.getStyleClass().add("secondary");
        resetButton.setOnAction(e -> confirmReset());
        toggleButton.getStyleClass().add("danger");
        toggleButton.setOnAction(e -> confirmToggle());

        Button refreshButton = new Button("Refresh");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(e -> refresh());

        bar.getChildren().addAll(resetButton, toggleButton, refreshButton);

        buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        // The two row buttons only make sense when a row is selected. The toggle says what it would do.
        table.getSelectionModel().selectedItemProperty().addListener((obs, was, now) -> updateButtons(now));
        updateButtons(null);

        getChildren().addAll(bar, table, statusLabel);
        refresh();
    }

    private void buildTable() {
        table.setPlaceholder(new Label("No accounts to show."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<AccountSummary, String> regCol = new TableColumn<>("Reg no");
        regCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRegNo()));

        TableColumn<AccountSummary, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));

        TableColumn<AccountSummary, String> roleCol = new TableColumn<>("Role");
        roleCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRole().getTitle()));

        TableColumn<AccountSummary, String> classCol = new TableColumn<>("Track and semester");
        classCol.setCellValueFactory(d -> new SimpleStringProperty(classText(d.getValue())));

        TableColumn<AccountSummary, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(statusText(d.getValue())));

        table.getColumns().addAll(List.of(regCol, nameCol, roleCol, classCol, statusCol));

        // Switched-off accounts are shown faded.
        table.setRowFactory(tv -> new TableRow<>() {
            @Override
            protected void updateItem(AccountSummary item, boolean empty) {
                super.updateItem(item, empty);
                setOpacity(!empty && item != null && !item.isActive() ? 0.55 : 1.0);
            }
        });
    }

    private static String classText(AccountSummary a) {
        if (a.getTrack() == null) return "-";
        return a.getTrack() + ", semester " + a.getSemester();
    }

    private static String statusText(AccountSummary a) {
        if (!a.isActive()) return "Deactivated";
        if (a.isMustChangePassword()) return "Temporary password";
        return "Active";
    }

    private void updateButtons(AccountSummary selected) {
        resetButton.setDisable(selected == null);
        toggleButton.setDisable(selected == null);
        if (selected != null) {
            toggleButton.setText(selected.isActive() ? "Deactivate" : "Reactivate");
        }
    }

    // Called when the tab is opened, and after every change.
    public void refresh() {
        request("Loading...", MessageType.LIST_ACCOUNTS, null, MessageType.ACCOUNT_LIST, reply -> {
            @SuppressWarnings("unchecked")
            List<AccountSummary> accounts = (List<AccountSummary>) reply.getPayload();
            table.setItems(FXCollections.observableArrayList(accounts));
            setStatus("", false);
        });
    }

    // One request on a background thread. If the reply is the expected one, onSuccess runs on the screen
    // thread. Anything else is shown as an error.
    private void request(String busyText, MessageType type, Serializable payload,
                         MessageType expected, Consumer<Message> onSuccess) {
        setStatus(busyText, false);

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(type, payload));

                Platform.runLater(() -> {
                    if (reply.getType() == expected) {
                        onSuccess.accept(reply);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> setStatus("Cannot reach the server.", true));
            }
        }).start();
    }

    // ---------------------------------------------------------------- register and hire

    private void showRegisterDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Register student");
        dialog.setHeaderText(null);

        TextField nameField = new TextField();
        nameField.setPromptText("Full name");

        ComboBox<String> trackBox = new ComboBox<>();
        trackBox.getItems().addAll(Catalog.TRACKS);
        trackBox.setPromptText("Track");

        ComboBox<Integer> semesterBox = new ComboBox<>();
        semesterBox.getItems().addAll(Catalog.SEMESTERS);
        semesterBox.setPromptText("Semester");

        VBox content = new VBox(8, new Label("Full name"), nameField,
                new Label("Track"), trackBox, new Label("Semester"), semesterBox);
        content.setPrefWidth(360);

        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Theme.apply(dialog);

        dialog.showAndWait().ifPresent(choice -> {
            if (choice != ButtonType.OK) {
                return;
            }
            String name = nameField.getText().trim();
            String track = trackBox.getValue();
            Integer semester = semesterBox.getValue();

            // The server checks all of this again. This only saves a round trip.
            if (name.isEmpty() || track == null || semester == null) {
                setStatus("Fill in the name, the track and the semester.", true);
                return;
            }

            request("Registering...", MessageType.REGISTER_STUDENT,
                    new RegisterStudentRequest(name, track, semester), MessageType.STUDENT_REGISTERED,
                    reply -> {
                        CredentialsDialog.show("Student registered", (TemporaryCredentials) reply.getPayload());
                        refresh();
                    });
        });
    }

    private void showHireDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Hire staff");
        dialog.setHeaderText(null);

        TextField nameField = new TextField();
        nameField.setPromptText("Full name");

        ComboBox<Role> roleBox = new ComboBox<>();
        roleBox.getItems().addAll(Role.INSTRUCTOR, Role.COUNSELLOR, Role.MAINTENANCE);
        roleBox.setPromptText("Role");
        roleBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(Role role) {
                return role == null ? "" : role.getTitle();
            }

            @Override
            public Role fromString(String s) {
                return null;
            }
        });

        VBox content = new VBox(8, new Label("Full name"), nameField, new Label("Role"), roleBox);
        content.setPrefWidth(360);

        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Theme.apply(dialog);

        dialog.showAndWait().ifPresent(choice -> {
            if (choice != ButtonType.OK) {
                return;
            }
            String name = nameField.getText().trim();
            Role role = roleBox.getValue();

            if (name.isEmpty() || role == null) {
                setStatus("Fill in the name and choose a role.", true);
                return;
            }

            request("Hiring...", MessageType.HIRE_STAFF, new HireStaffRequest(name, role),
                    MessageType.STAFF_HIRED, reply -> {
                        CredentialsDialog.show("Staff member hired", (TemporaryCredentials) reply.getPayload());
                        refresh();
                    });
        });
    }

    // ---------------------------------------------------------------- reset and deactivate

    private void confirmReset() {
        AccountSummary selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }

        if (confirm("Reset the password for " + selected.getName() + " (" + selected.getRegNo() + ")?\n\n"
                + "They get a new temporary password and are signed out everywhere.")) {
            request("Resetting...", MessageType.RESET_PASSWORD, selected.getRegNo(), MessageType.PASSWORD_RESET,
                    reply -> {
                        CredentialsDialog.show("Password reset", (TemporaryCredentials) reply.getPayload());
                        refresh();
                    });
        }
    }

    private void confirmToggle() {
        AccountSummary selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }

        boolean activate = !selected.isActive();
        String question = activate
                ? "Reactivate " + selected.getName() + " (" + selected.getRegNo() + ")?"
                : "Deactivate " + selected.getName() + " (" + selected.getRegNo() + ")?\n\n"
                + "They are signed out at once and cannot log in until reactivated. Their records are kept.";

        if (confirm(question)) {
            request(activate ? "Reactivating..." : "Deactivating...", MessageType.SET_ACCOUNT_ACTIVE,
                    new SetActiveRequest(selected.getRegNo(), activate), MessageType.ACCOUNT_UPDATED,
                    reply -> refresh());
        }
    }

    private boolean confirm(String text) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, text, ButtonType.OK, ButtonType.CANCEL);
        alert.setHeaderText(null);
        Theme.apply(alert);
        return alert.showAndWait().filter(choice -> choice == ButtonType.OK).isPresent();
    }

    // Red for problems, quiet text for everything else. Readable on the light and the dark palette.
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