package com.uniapp.client;

import com.uniapp.client.net.*;
import com.uniapp.client.ui.MainWindow;
import com.uniapp.client.ui.Theme;
import com.uniapp.common.message.*;
import com.uniapp.common.model.UserInfo;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class ClientMain extends Application {

    private static final String APP_NAME = "Crosscheck";
    private static final String DEFAULT_SERVER = "localhost";

    private TextField regField;
    private PasswordField passField;
    private TextField serverField;
    private Button loginButton;
    private Button themeButton;
    private Label statusLabel;
    private Stage stage;
    private Scene loginScene;

    @Override
    public void start(Stage stage) {
        Label title = new Label(APP_NAME);
        title.getStyleClass().add("app-title");

        Label subtitle = new Label("Sign in with your registration number");
        subtitle.getStyleClass().add("muted");

        regField = new TextField();
        regField.setPromptText("Registration number");
        regField.setMaxWidth(260);

        passField = new PasswordField();
        passField.setPromptText("Password");
        passField.setMaxWidth(260);
        passField.setOnAction(e -> handleLogin()); // Enter key submits

        // Which machine is running the server. "localhost" means this same computer.
        serverField = new TextField(DEFAULT_SERVER);
        serverField.setPromptText("Server address");
        serverField.setMaxWidth(260);
        serverField.setOnAction(e -> handleLogin());

        Label serverHint = new Label("Server address (ask your instructor)");
        serverHint.getStyleClass().add("muted");

        loginButton = new Button("Login");
        loginButton.setDefaultButton(true);
        loginButton.setMaxWidth(260);
        loginButton.setOnAction(e -> handleLogin());

        statusLabel = new Label("");
        statusLabel.setWrapText(true);
        statusLabel.setMaxWidth(260);

        // Light / dark switch. The button names the mode you would switch to.
        themeButton = new Button(Theme.switchLabel());
        themeButton.getStyleClass().add("secondary");
        themeButton.setOnAction(e -> {
            Theme.toggle(loginScene);
            themeButton.setText(Theme.switchLabel());
        });

        VBox root = new VBox(12, title, subtitle, regField, passField, serverHint, serverField,
                loginButton, statusLabel, themeButton);
        root.getStyleClass().add("login-root");
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30));

        this.stage = stage;
        loginScene = new Scene(root, 360, 500);
        Theme.apply(loginScene);

        stage.setTitle(APP_NAME);
        stage.setScene(loginScene);
        stage.show();
    }

    // JavaFX calls this when the window closes. Closing the socket lets the server see the disconnect immediately.
    @Override
    public void stop() {
        if (Session.connection != null) {
            Session.connection.close();
        }
    }

    private void handleLogin() {
        // Read the fields here, on the UI thread, before starting the background thread.
        String reg = regField.getText().trim();
        String pass = passField.getText();
        String typedServer = serverField.getText().trim();
        String host = typedServer.isEmpty() ? DEFAULT_SERVER : typedServer;

        if (reg.isEmpty() || pass.isEmpty()) {
            setStatus("Enter your registration number and password.", true);
            return;
        }

        loginButton.setDisable(true);
        setStatus("Connecting...", false);

        // Socket work must never run on the UI thread, or the window freezes.
        new Thread(() -> {
            try {
                // If the user changed the server address since the last attempt, start over with a new connection.
                if (Session.connection != null && !Session.connection.getHost().equals(host)) {
                    Session.connection.close();
                    Session.connection = null;
                }

                // One connection for the whole session. Created on first use, reused for retries.
                if (Session.connection == null) {
                    Session.connection = new ServerConnection(host);
                }

                Message reply = Session.connection.request(
                        new Message(MessageType.LOGIN, new LoginRequest(reg, pass)));

                if (reply.getType() == MessageType.LOGIN_OK) {
                    Session.user = (UserInfo) reply.getPayload();
                } else {
                    Session.user = null;
                }

                // UI changes from a background thread must go through Platform.runLater().
                Platform.runLater(() -> {
                    if (reply.getType() == MessageType.LOGIN_OK) {
                        UserInfo info = (UserInfo) reply.getPayload();
                        stage.setScene(MainWindow.create(info, this::logout));
                    } else if (reply.getType() == MessageType.LOGIN_FAIL) {
                        setStatus(String.valueOf(reply.getPayload()), true);
                    } else {
                        setStatus("Unexpected reply from server.", true);
                    }
                    loginButton.setDisable(false);
                });
            } catch (Exception ex) {
                // After a timeout or broken pipe the stream may be out of step, so drop the connection.
                // The next click builds a fresh one.
                if (Session.connection != null) {
                    Session.connection.close();
                    Session.connection = null;
                }
                Session.user = null;

                Platform.runLater(() -> {
                    setStatus("Cannot reach the server at " + host + ".", true);
                    loginButton.setDisable(false);
                });
            }
        }).start();
    }

    // Red for problems, green for good news. Both are readable on the light and the dark palette.
    private void setStatus(String text, boolean error) {
        statusLabel.setText(text);
        statusLabel.setStyle(error ? "-fx-text-fill: #e5484d;" : "-fx-text-fill: #2a9d57;");
    }

    private void logout() {
        if (Session.connection != null) {
            Session.connection.close();
            Session.connection = null;
        }
        Session.user = null;
        passField.clear();
        statusLabel.setText("");

        // The mode may have been switched while logged in, so restyle the login screen before showing it.
        Theme.apply(loginScene);
        themeButton.setText(Theme.switchLabel());
        stage.setScene(loginScene);
    }

    public static void main(String[] args) {
        launch(args);
    }
}