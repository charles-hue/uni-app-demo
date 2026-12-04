package com.uniapp.client.ui;

import com.uniapp.client.net.Session;
import com.uniapp.common.message.Message;
import com.uniapp.common.message.MessageType;
import com.uniapp.common.message.OpenRequest;
import com.uniapp.common.model.AttendanceRecord;
import com.uniapp.common.model.CourseInfo;
import com.uniapp.common.model.Role;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;
import javafx.util.StringConverter;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

// The Attendance tab. What you see depends on who you are:
//  - a student sees a box to type the class code and check in
//  - an instructor (OPEN_ATTENDANCE permission) sees controls to open and close a session and a live list
//  - anyone else sees a short notice
// The server checks every one of these rules again. Hiding things here is only a convenience.
public class AttendanceTab extends VBox {

    private static final int POLL_SECONDS = 5;

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());

    private final Label statusLabel = new Label("");

    // Instructor view
    private ComboBox<CourseInfo> courseBox;
    private Spinner<Integer> lateSpinner;
    private Spinner<Integer> closeSpinner;
    private Label codeLabel;
    private Label summaryLabel;
    private TableView<AttendanceRecord> table;
    private Button openButton;
    private Button closeButton;
    private boolean instructor = false;
    private boolean sessionActive = false; // true between "Open" and "Close", so the list updates live

    // Student view
    private TextField codeField;
    private Button checkInButton;

    // Instructor only: refreshes the list of check-ins while a session is open.
    private final Timeline timer = new Timeline(
            new KeyFrame(Duration.seconds(POLL_SECONDS), e -> tick()));

    public AttendanceTab() {
        setSpacing(12);
        setPadding(new Insets(14));

        if (Session.user.getRole() == Role.STUDENT) {
            buildStudentView();
        } else if (Session.user.hasPermission("OPEN_ATTENDANCE")) {
            instructor = true;
            buildInstructorView();
        } else {
            getChildren().add(new Label("Attendance tools are not available for this account."));
        }

        timer.setCycleCount(Timeline.INDEFINITE);
    }

    // Called when the tab is opened.
    public void startAutoRefresh() {
        if (instructor && sessionActive) {
            timer.play();
        }
    }

    // Called when the user switches to another tab.
    public void stopAutoRefresh() {
        timer.pause();
    }

    private void tick() {
        // Stop for good when the user has logged out, or when this tab's window has been replaced
        // (for example after visiting the change-password screen, which builds a fresh main window).
        if (Session.user == null || getScene() == null || getScene().getWindow() == null) {
            timer.stop();
            return;
        }
        if (sessionActive) {
            loadRecords(false);
        }
    }

    // ================================================================ student

    private void buildStudentView() {
        Label heading = new Label("Check in to a class");
        heading.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        Label hint = new Label("Enter the 4-digit code your instructor gives you.");
        hint.getStyleClass().add("muted");

        codeField = new TextField();
        codeField.setPromptText("Code");
        codeField.setMaxWidth(140);
        codeField.setOnAction(e -> checkIn());

        checkInButton = new Button("Check in");
        checkInButton.getStyleClass().add("go");
        checkInButton.setOnAction(e -> checkIn());

        HBox row = new HBox(10, codeField, checkInButton);
        row.setAlignment(Pos.CENTER_LEFT);

        getChildren().addAll(heading, hint, row, statusLabel);
    }

    private void checkIn() {
        // Read the field here, on the UI thread, before starting the background thread.
        String code = codeField.getText().trim();

        if (code.isEmpty()) {
            setStatus("Enter the code first.", true);
            return;
        }

        checkInButton.setDisable(true);
        setStatus("Checking in...", false);

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(MessageType.CHECK_IN, code));

                Platform.runLater(() -> {
                    checkInButton.setDisable(false);
                    if (reply.getType() == MessageType.CHECKIN_OK) {
                        codeField.clear();
                        setStatus("Checked in: " + reply.getPayload(), false);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    checkInButton.setDisable(false);
                    setStatus("Cannot reach server.", true);
                });
            }
        }).start();
    }

    // ================================================================ instructor

    private void buildInstructorView() {
        courseBox = new ComboBox<>();
        courseBox.setPromptText("Choose a course");
        courseBox.setConverter(new StringConverter<>() {
            @Override
            public String toString(CourseInfo c) {
                return c == null ? "" : c.getName();
            }

            @Override
            public CourseInfo fromString(String s) {
                return null;
            }
        });

        lateSpinner = new Spinner<>(0, 180, 10);
        closeSpinner = new Spinner<>(1, 480, 30);
        lateSpinner.setPrefWidth(90);
        closeSpinner.setPrefWidth(90);

        HBox settings = new HBox(10,
                new Label("Course:"), courseBox,
                new Label("Late after (min):"), lateSpinner,
                new Label("Closes after (min):"), closeSpinner);
        settings.setAlignment(Pos.CENTER_LEFT);

        openButton = new Button("Open attendance");
        openButton.getStyleClass().add("go");
        openButton.setOnAction(e -> openSession());

        closeButton = new Button("Close attendance");
        closeButton.setOnAction(e -> closeSession());

        Button refreshButton = new Button("Refresh list");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(e -> loadRecords(true));

        HBox buttons = new HBox(10, openButton, closeButton, refreshButton);

        Label codeCaption = new Label("Class code (read it out to the class):");
        codeCaption.getStyleClass().add("muted");
        codeLabel = new Label("----");
        codeLabel.setStyle("-fx-font-size: 36px; -fx-font-weight: bold;");

        summaryLabel = new Label("");
        summaryLabel.setStyle("-fx-font-weight: bold;");

        table = buildTable();
        VBox.setVgrow(table, Priority.ALWAYS);

        getChildren().addAll(settings, buttons, codeCaption, codeLabel, summaryLabel, table, statusLabel);

        loadCourses();
        loadRecords(false); // shows the last session's records, if there is one
    }

    private TableView<AttendanceRecord> buildTable() {
        TableView<AttendanceRecord> t = new TableView<>();
        t.setPlaceholder(new Label("No check-ins yet."));
        t.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<AttendanceRecord, String> regCol = new TableColumn<>("Reg no");
        regCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getRegNo()));

        TableColumn<AttendanceRecord, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getName()));

        TableColumn<AttendanceRecord, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(d -> new SimpleStringProperty(d.getValue().getStatus().name()));

        TableColumn<AttendanceRecord, String> timeCol = new TableColumn<>("Time");
        timeCol.setCellValueFactory(d -> new SimpleStringProperty(
                d.getValue().getTime() == 0 ? "-" : TIME.format(Instant.ofEpochMilli(d.getValue().getTime()))));

        t.getColumns().addAll(List.of(regCol, nameCol, statusCol, timeCol));
        return t;
    }

    private void loadCourses() {
        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(MessageType.GET_MY_COURSES, null));

                if (reply.getType() == MessageType.COURSE_LIST) {
                    @SuppressWarnings("unchecked")
                    List<CourseInfo> courses = (List<CourseInfo>) reply.getPayload();
                    Platform.runLater(() -> {
                        courseBox.setItems(FXCollections.observableArrayList(courses));
                        if (courses.isEmpty()) {
                            setStatus("No courses are assigned to you.", true);
                        } else {
                            courseBox.getSelectionModel().selectFirst();
                        }
                    });
                } else {
                    Platform.runLater(() -> setStatus(String.valueOf(reply.getPayload()), true));
                }
            } catch (Exception ex) {
                Platform.runLater(() -> setStatus("Cannot reach server.", true));
            }
        }).start();
    }

    private void openSession() {
        // Read the controls here, on the UI thread, before starting the background thread.
        CourseInfo course = courseBox.getValue();
        int lateAfter = lateSpinner.getValue();
        int closeAfter = closeSpinner.getValue();

        if (course == null) {
            setStatus("Choose a course first.", true);
            return;
        }
        if (lateAfter > closeAfter) {
            setStatus("'Late after' cannot be longer than 'Closes after'.", true);
            return;
        }

        openButton.setDisable(true);
        setStatus("Opening...", false);

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(
                        MessageType.OPEN_ATTENDANCE, new OpenRequest(course.getId(), lateAfter, closeAfter)));

                Platform.runLater(() -> {
                    openButton.setDisable(false);
                    if (reply.getType() == MessageType.ATTENDANCE_OPENED) {
                        codeLabel.setText(String.valueOf(reply.getPayload()));
                        setStatus("Attendance is open for " + course.getName() + ".", false);
                        sessionActive = true;
                        timer.play();
                        loadRecords(false);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    openButton.setDisable(false);
                    setStatus("Cannot reach server.", true);
                });
            }
        }).start();
    }

    private void closeSession() {
        closeButton.setDisable(true);
        setStatus("Closing...", false);

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(MessageType.CLOSE_ATTENDANCE, null));

                Platform.runLater(() -> {
                    closeButton.setDisable(false);
                    if (reply.getType() == MessageType.ATTENDANCE_CLOSED) {
                        sessionActive = false;
                        timer.pause();
                        codeLabel.setText("----");
                        setStatus("Attendance closed.", false);
                        loadRecords(false); // now includes the students who were absent
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    closeButton.setDisable(false);
                    setStatus("Cannot reach server.", true);
                });
            }
        }).start();
    }

    // Asks the server for the records of this instructor's latest session.
    // showErrors is false for quiet background refreshes.
    private void loadRecords(boolean showErrors) {
        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(MessageType.GET_SESSION_RECORDS, null));

                if (reply.getType() == MessageType.SESSION_RECORDS) {
                    @SuppressWarnings("unchecked")
                    List<AttendanceRecord> records = (List<AttendanceRecord>) reply.getPayload();
                    Platform.runLater(() -> showRecords(records));
                } else if (showErrors) {
                    Platform.runLater(() -> setStatus(String.valueOf(reply.getPayload()), true));
                }
            } catch (Exception ex) {
                if (showErrors) {
                    Platform.runLater(() -> setStatus("Cannot reach server.", true));
                }
            }
        }).start();
    }

    private void showRecords(List<AttendanceRecord> records) {
        table.setItems(FXCollections.observableArrayList(records));

        int present = 0;
        int late = 0;
        int absent = 0;
        for (AttendanceRecord r : records) {
            switch (r.getStatus()) {
                case PRESENT -> present++;
                case LATE -> late++;
                case ABSENT -> absent++;
            }
        }
        summaryLabel.setText("Present: " + present + "    Late: " + late + "    Absent: " + absent);
    }

    // ================================================================ shared

    // Red for problems, green for good news. Both are readable on the light and the dark palette.
    private void setStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.setStyle(error ? "-fx-text-fill: #e5484d;" : "-fx-text-fill: #2a9d57;");
    }
}