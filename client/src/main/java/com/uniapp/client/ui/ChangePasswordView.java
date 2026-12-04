package com.uniapp.client.ui;

import com.uniapp.client.net.Session;
import com.uniapp.common.message.ChangePasswordRequest;
import com.uniapp.common.message.Message;
import com.uniapp.common.message.MessageType;
import com.uniapp.common.model.UserInfo;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

// The change-password screen. It is used in two situations:
//  - forced: the account has a temporary password, so this screen comes straight after login
//    and the only way out is to change it or log out
//  - voluntary: opened from the Password button in the header, and Cancel goes back
public class ChangePasswordView {

    private static final int MIN_LENGTH = 8;

    // onDone receives the updated user once the server has accepted the new password.
    public static Scene create(UserInfo user, boolean forced, Consumer<UserInfo> onDone, Runnable onCancel) {
        Label title = new Label("New password");
        title.getStyleClass().add("app-title");

        Label subtitle = new Label(forced
                ? "Your account has a temporary password. Choose your own before you continue."
                : "Enter your current password, then choose a new one.");
        subtitle.getStyleClass().add("muted");
        subtitle.setWrapText(true);
        subtitle.setMaxWidth(300);

        PasswordField currentField = new PasswordField();
        currentField.setPromptText(forced ? "Temporary password" : "Current password");
        currentField.setMaxWidth(300);

        PasswordField newField = new PasswordField();
        newField.setPromptText("New password");
        newField.setMaxWidth(300);

        PasswordField confirmField = new PasswordField();
        confirmField.setPromptText("Confirm new password");
        confirmField.setMaxWidth(300);

        Label rules = new Label("At least " + MIN_LENGTH + " characters, and not your registration number.");
        rules.getStyleClass().add("muted");
        rules.setWrapText(true);
        rules.setMaxWidth(300);

        Label status = new Label("");
        status.setWrapText(true);
        status.setMaxWidth(300);

        Button changeButton = new Button("Change password");
        changeButton.setDefaultButton(true);
        changeButton.setMaxWidth(300);

        Button cancelButton = new Button(forced ? "Log out" : "Cancel");
        cancelButton.getStyleClass().add("secondary");
        cancelButton.setMaxWidth(300);
        cancelButton.setOnAction(e -> onCancel.run());

        changeButton.setOnAction(e -> {
            // Read the fields here, on the UI thread, before starting the background thread.
            String current = currentField.getText();
            String next = newField.getText();
            String confirm = confirmField.getText();

            // These checks only save a round trip. The server checks everything again.
            if (current.isEmpty() || next.isEmpty() || confirm.isEmpty()) {
                showError(status, "Fill in all three boxes.");
                return;
            }
            if (!next.equals(confirm)) {
                showError(status, "The two new passwords do not match.");
                return;
            }
            if (next.length() < MIN_LENGTH) {
                showError(status, "The new password must be at least " + MIN_LENGTH + " characters.");
                return;
            }

            changeButton.setDisable(true);
            cancelButton.setDisable(true);
            showQuiet(status, "Saving...");

            new Thread(() -> {
                try {
                    Message reply = Session.connection.request(new Message(
                            MessageType.CHANGE_PASSWORD, new ChangePasswordRequest(current, next)));

                    Platform.runLater(() -> {
                        if (reply.getType() == MessageType.PASSWORD_CHANGED) {
                            onDone.accept((UserInfo) reply.getPayload());
                        } else {
                            changeButton.setDisable(false);
                            cancelButton.setDisable(false);
                            showError(status, String.valueOf(reply.getPayload()));
                        }
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        changeButton.setDisable(false);
                        cancelButton.setDisable(false);
                        showError(status, "Cannot reach the server.");
                    });
                }
            }).start();
        });

        VBox root = new VBox(12, title, subtitle, currentField, newField, confirmField, rules,
                changeButton, cancelButton, status);
        root.getStyleClass().add("login-root");
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30));

        Scene scene = new Scene(root, 400, 520);
        Theme.apply(scene);
        return scene;
    }

    private static void showError(Label label, String text) {
        label.setText(text);
        label.setStyle("-fx-text-fill: #e5484d;");
    }

    private static void showQuiet(Label label, String text) {
        label.setText(text);
        label.getStyleClass().remove("muted");
        label.getStyleClass().add("muted");
        label.setStyle("");
    }
}