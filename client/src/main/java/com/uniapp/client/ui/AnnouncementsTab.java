package com.uniapp.client.ui;

import com.uniapp.client.net.Session;
import com.uniapp.common.message.Message;
import com.uniapp.common.message.MessageType;
import com.uniapp.common.model.Announcement;
import com.uniapp.common.model.Catalog;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

// The Announcements tab. Everyone sees the list the server sends them.
// Users with POST_ANNOUNCEMENT see the post form, and can edit or delete their own posts.
// A user with DELETE_ANY_ANNOUNCEMENT (the manager) can delete anyone's post.
// While the tab is showing, the list is re-checked every POLL_SECONDS (polling).
public class AnnouncementsTab extends VBox {

    private static final int POLL_SECONDS = 10;

    private static final String EVERYONE = "Everyone";
    private static final String ALL_SEMESTERS = "All semesters";
    private static final String SEMESTER_PREFIX = "Semester ";

    private static final DateTimeFormatter FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(ZoneId.systemDefault());

    private final VBox listBox = new VBox(10);
    private final Label statusLabel = new Label("");

    // Ticks on the UI thread. The network work itself still runs on a background thread (see refresh).
    private final Timeline timer = new Timeline(
            new KeyFrame(Duration.seconds(POLL_SECONDS), e -> tick()));

    // Remembers what is currently drawn, so an unchanged list is not redrawn (which would reset scrolling).
    private String lastSignature = "";

    private TextField titleField;
    private TextArea bodyArea;
    private ComboBox<String> trackBox;
    private ComboBox<String> semesterBox;
    private Button postButton;

    public AnnouncementsTab() {
        setSpacing(12);
        setPadding(new Insets(14));

        // The server also checks this permission. Hiding the form here is only a convenience.
        if (Session.user.hasPermission("POST_ANNOUNCEMENT")) {
            getChildren().add(buildPostForm());
        }

        Button refreshButton = new Button("Refresh");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(e -> refresh(true));
        HBox bar = new HBox(10, refreshButton, statusLabel);
        bar.setAlignment(Pos.CENTER_LEFT);

        listBox.setPadding(new Insets(4));
        ScrollPane scroll = new ScrollPane(listBox);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        getChildren().addAll(bar, scroll);

        timer.setCycleCount(Timeline.INDEFINITE);
        startAutoRefresh(); // load now and begin polling
    }

    // Called when the tab is opened: refresh immediately, then keep refreshing.
    public void startAutoRefresh() {
        refresh(true);
        timer.play();
    }

    // Called when the user switches to another tab: no point polling a tab nobody is looking at.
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
        refresh(false);
    }

    private VBox buildPostForm() {
        titleField = new TextField();
        titleField.setPromptText("Title");
        titleField.setMaxWidth(300);

        bodyArea = new TextArea();
        bodyArea.setPromptText("Write the announcement...");
        bodyArea.setMaxWidth(400);
        bodyArea.setPrefRowCount(3);
        bodyArea.setWrapText(true);

        // Audience: everyone, or one track, or one track and one semester.
        trackBox = new ComboBox<>();
        trackBox.getItems().add(EVERYONE);
        trackBox.getItems().addAll(Catalog.TRACKS);
        trackBox.setValue(EVERYONE);

        semesterBox = new ComboBox<>();
        semesterBox.getItems().add(ALL_SEMESTERS);
        for (Integer s : Catalog.SEMESTERS) {
            semesterBox.getItems().add(SEMESTER_PREFIX + s);
        }
        semesterBox.setValue(ALL_SEMESTERS);
        semesterBox.setDisable(true); // a semester only makes sense once a track is chosen

        trackBox.setOnAction(e -> {
            boolean everyone = EVERYONE.equals(trackBox.getValue());
            semesterBox.setDisable(everyone);
            if (everyone) {
                semesterBox.setValue(ALL_SEMESTERS);
            }
        });

        HBox audienceRow = new HBox(8, new Label("Send to:"), trackBox, semesterBox);
        audienceRow.setAlignment(Pos.CENTER_LEFT);

        postButton = new Button("Post");
        postButton.setOnAction(e -> post());

        VBox form = new VBox(8, titleField, bodyArea, audienceRow, postButton);
        form.setPadding(new Insets(0, 0, 10, 0));
        return form;
    }

    // null means "every track".
    private String selectedTrack() {
        String value = trackBox.getValue();
        return EVERYONE.equals(value) ? null : value;
    }

    // null means "every semester".
    private Integer selectedSemester() {
        String value = semesterBox.getValue();
        if (selectedTrack() == null || ALL_SEMESTERS.equals(value)) {
            return null;
        }
        return Integer.valueOf(value.substring(SEMESTER_PREFIX.length()));
    }

    // Asks the server for the announcements this user may see. showLoading is false for quiet background polls.
    private void refresh(boolean showLoading) {
        if (showLoading) {
            setStatus("Loading...", false);
        }

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(
                        new Message(MessageType.GET_ANNOUNCEMENTS, null));

                if (reply.getType() == MessageType.ANNOUNCEMENT_LIST) {
                    @SuppressWarnings("unchecked")
                    List<Announcement> items = (List<Announcement>) reply.getPayload();
                    Platform.runLater(() -> {
                        // Only redraw if something changed. The signature lists every announcement with its
                        // last-edited time, so a new post, a deletion and an edit each change it.
                        String signature = signatureOf(items);
                        if (!signature.equals(lastSignature)) {
                            lastSignature = signature;
                            showList(items);
                        }
                        setStatus("", false);
                    });
                } else {
                    Platform.runLater(() -> setStatus(String.valueOf(reply.getPayload()), true));
                }
            } catch (Exception ex) {
                Platform.runLater(() -> Session.connectionLost());
            }
        }).start();
    }

    private static String signatureOf(List<Announcement> items) {
        StringBuilder sb = new StringBuilder();
        for (Announcement a : items) {
            sb.append(a.getId()).append(':').append(a.getEditedAt()).append(';');
        }
        return sb.toString();
    }

    // Sends a new announcement. The server fills in the author and the time itself.
    private void post() {
        // Read the fields here, on the UI thread, before starting the background thread.
        String title = titleField.getText().trim();
        String body = bodyArea.getText().trim();
        String track = selectedTrack();
        Integer semester = selectedSemester();

        if (title.isEmpty() || body.isEmpty()) {
            setStatus("Enter a title and a message.", true);
            return;
        }

        postButton.setDisable(true);
        setStatus("Posting...", false);

        new Thread(() -> {
            try {
                // id, author name, author reg number and times are placeholders: the server ignores them.
                Announcement a = new Announcement(null, title, body, "", "", track, semester, 0L, 0L);
                Message reply = Session.connection.request(
                        new Message(MessageType.POST_ANNOUNCEMENT, a));

                Platform.runLater(() -> {
                    postButton.setDisable(false);
                    if (reply.getType() == MessageType.ANNOUNCEMENT_POSTED) {
                        titleField.clear();
                        bodyArea.clear();
                        trackBox.setValue(EVERYONE);
                        semesterBox.setValue(ALL_SEMESTERS);
                        semesterBox.setDisable(true);
                        refresh(true);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    postButton.setDisable(false);
                    Session.connectionLost();
                });
            }
        }).start();
    }

    private void showList(List<Announcement> items) {
        listBox.getChildren().clear();

        if (items.isEmpty()) {
            listBox.getChildren().add(new Label("No announcements yet."));
            return;
        }

        for (Announcement a : items) {
            Label title = new Label(a.getTitle());
            title.setStyle("-fx-font-weight: bold; -fx-font-size: 15px;");

            Label meta = new Label(a.getAuthorName()
                    + "  -  " + FORMAT.format(Instant.ofEpochMilli(a.getCreatedAt()))
                    + "  -  To: " + audienceText(a)
                    + (a.getEditedAt() > 0 ? "  -  edited" : ""));
            meta.getStyleClass().add("muted");

            Label body = new Label(a.getBody());
            body.setWrapText(true);

            // Buttons are only offered where the user is allowed to use them. The server checks again.
            HBox actions = new HBox(6);
            if (isMine(a)) {
                Button edit = new Button("Edit");
                edit.getStyleClass().add("secondary");
                edit.setOnAction(e -> showEditDialog(a));
                actions.getChildren().add(edit);
            }
            if (canDelete(a)) {
                Button delete = new Button("Delete");
                delete.getStyleClass().add("danger");
                delete.setOnAction(e -> confirmDelete(a));
                actions.getChildren().add(delete);
            }

            VBox card;
            if (actions.getChildren().isEmpty()) {
                card = new VBox(4, title, meta, body);
            } else {
                Region spacer = new Region();
                HBox.setHgrow(spacer, Priority.ALWAYS);
                HBox titleRow = new HBox(10, title, spacer, actions);
                titleRow.setAlignment(Pos.CENTER_LEFT);
                card = new VBox(4, titleRow, meta, body);
            }
            card.getStyleClass().add("card");
            listBox.getChildren().add(card);
            listBox.setMaxWidth(900);
        }
    }

    // You wrote it, and you can still post. Only then can you edit it.
    private boolean isMine(Announcement a) {
        return Session.user.hasPermission("POST_ANNOUNCEMENT")
                && Session.user.getRegNo().equals(a.getAuthorRegNo());
    }

    // You may delete your own, or anyone's if you are a moderator (the manager).
    private boolean canDelete(Announcement a) {
        return isMine(a) || Session.user.hasPermission("DELETE_ANY_ANNOUNCEMENT");
    }

    // ---------------------------------------------------------------- edit

    private void showEditDialog(Announcement a) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Edit announcement");
        dialog.setHeaderText(null);

        TextField titleInput = new TextField(a.getTitle());
        TextArea bodyInput = new TextArea(a.getBody());
        bodyInput.setWrapText(true);
        bodyInput.setPrefRowCount(5);

        VBox content = new VBox(8, new Label("Title"), titleInput, new Label("Message"), bodyInput);
        content.setPrefWidth(420);

        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Theme.apply(dialog);

        dialog.showAndWait().ifPresent(choice -> {
            if (choice == ButtonType.OK) {
                editAnnouncement(a, titleInput.getText().trim(), bodyInput.getText().trim());
            }
        });
    }

    private void editAnnouncement(Announcement original, String newTitle, String newBody) {
        if (newTitle.isEmpty() || newBody.isEmpty()) {
            setStatus("A title and a message are required.", true);
            return;
        }

        setStatus("Saving...", false);

        new Thread(() -> {
            try {
                // Only the id, title and body are read by the server. Everything else is a placeholder.
                Announcement edited = new Announcement(original.getId(), newTitle, newBody,
                        "", "", null, null, 0L, 0L);
                Message reply = Session.connection.request(
                        new Message(MessageType.EDIT_ANNOUNCEMENT, edited));

                Platform.runLater(() -> {
                    if (reply.getType() == MessageType.ANNOUNCEMENT_EDITED) {
                        refresh(true);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> Session.connectionLost());
            }
        }).start();
    }

    // ---------------------------------------------------------------- delete

    private void confirmDelete(Announcement a) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Delete \"" + a.getTitle() + "\"? This cannot be undone.",
                ButtonType.OK, ButtonType.CANCEL);
        alert.setHeaderText(null);
        Theme.apply(alert);

        alert.showAndWait().ifPresent(choice -> {
            if (choice == ButtonType.OK) {
                deleteAnnouncement(a.getId());
            }
        });
    }

    private void deleteAnnouncement(String id) {
        setStatus("Deleting...", false);

        new Thread(() -> {
            try {
                Message reply = Session.connection.request(new Message(MessageType.DELETE_ANNOUNCEMENT, id));

                Platform.runLater(() -> {
                    if (reply.getType() == MessageType.ANNOUNCEMENT_DELETED) {
                        refresh(true);
                    } else {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    }
                });
            } catch (Exception ex) {
                Platform.runLater(() -> Session.connectionLost());
            }
        }).start();
    }

    private static String audienceText(Announcement a) {
        if (a.getTrack() == null) return EVERYONE;
        if (a.getSemester() == null) return a.getTrack();
        return a.getTrack() + ", semester " + a.getSemester();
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