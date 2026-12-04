package com.uniapp.client.ui;

import com.uniapp.common.model.TemporaryCredentials;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.VBox;

// Shows a new account's reg number and temporary password to the admin, once.
// The server keeps only a hash of the password, so after this dialog closes it cannot be shown again.
public class CredentialsDialog {

    public static void show(String heading, TemporaryCredentials credentials) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle(heading);
        dialog.setHeaderText(null);

        Label title = new Label(heading);
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");

        Label note = new Label("Give these to the person now. The temporary password is shown only once, "
                + "and they must choose their own at first login.");
        note.setWrapText(true);
        note.setMaxWidth(380);
        note.getStyleClass().add("muted");

        VBox content = new VBox(8,
                title,
                note,
                new Label("Name"), readOnly(credentials.getName()),
                new Label("Registration number"), readOnly(credentials.getRegNo()),
                new Label("Temporary password"), readOnly(credentials.getTemporaryPassword()));
        content.setPadding(new Insets(4));
        content.setPrefWidth(400);

        ButtonType copy = new ButtonType("Copy details", ButtonBar.ButtonData.LEFT);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().addAll(copy, ButtonType.CLOSE);

        // The Copy button must not close the dialog, so its click is handled here and consumed.
        Button copyButton = (Button) dialog.getDialogPane().lookupButton(copy);
        copyButton.addEventFilter(ActionEvent.ACTION, e -> {
            ClipboardContent text = new ClipboardContent();
            text.putString("Registration number: " + credentials.getRegNo()
                    + "\nTemporary password: " + credentials.getTemporaryPassword());
            Clipboard.getSystemClipboard().setContent(text);
            copyButton.setText("Copied");
            e.consume();
        });

        Theme.apply(dialog);
        dialog.showAndWait();
    }

    private static TextField readOnly(String text) {
        TextField field = new TextField(text);
        field.setEditable(false);
        return field;
    }
}