package com.uniapp.client;

import com.uniapp.client.net.*;
import com.uniapp.client.ui.ChangePasswordView;
import com.uniapp.client.ui.IdleLogout;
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
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.prefs.Preferences;

public class ClientMain extends Application {

    private static final String APP_NAME = "Crosscheck";
    private static final String DEFAULT_SERVER = "localhost";

    // Signed out after this long without the user touching the mouse or keyboard.
    private static final int IDLE_MINUTES = 15;

    // Remembered between runs on this computer: the last reg number and server address. Never the password.
    private static final Preferences PREFS = Preferences.userNodeForPackage(ClientMain.class);
    private static final String PREF_REG = "lastReg";
    private static final String PREF_SERVER = "lastServer";

    private TextField regField;
    private PasswordField passField;
    private TextField passVisible;
    private CheckBox showPassword;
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

        regField = new TextField(PREFS.get(PREF_REG, ""));
        regField.setPromptText("Registration number");
        regField.setMaxWidth(260);

        passField = new PasswordField();
        passField.setPromptText("Password");
        passField.setMaxWidth(260);
        passField.setOnAction(e -> handleLogin()); // Enter key submits

        // "Show password" swaps in a plain text box that always holds the same text as the hidden one.
        passVisible = new TextField();
        passVisible.setPromptText("Password");
        passVisible.setMaxWidth(260);
        passVisible.textProperty().bindBidirectional(passField.textProperty());
        passVisible.setOnAction(e -> handleLogin());
        passVisible.setVisible(false);
        passVisible.setManaged(false);

        showPassword = new CheckBox("Show password");
        showPassword.selectedProperty().addListener((obs, was, isNow) -> {
            passVisible.setVisible(isNow);
            passVisible.setManaged(isNow);
            passField.setVisible(!isNow);
            passField.setManaged(!isNow);
        });

        StackPane passwordBox = new StackPane(passField, passVisible);
        passwordBox.setMaxWidth(260);

        // Which machine is running the server. "localhost" means this same computer.
        serverField = new TextField(PREFS.get(PREF_SERVER, DEFAULT_SERVER));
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

        VBox root = new VBox(12, title, subtitle, regField, passwordBox, showPassword, serverHint, serverField,
                loginButton, statusLabel, themeButton);
        root.getStyleClass().add("login-root");
        root.setAlignment(Pos.CENTER);
        root.setPadding(new Insets(30));

        this.stage = stage;
        loginScene = new Scene(root, 360, 540);
        Theme.apply(loginScene);

        stage.setTitle(APP_NAME);
        stage.setScene(loginScene);
        stage.show();

        // Any screen that loses its connection reports it here, and the user lands back on the login screen.
        Session.onConnectionLost = this::sessionEnded;

        // Start in the box that still needs filling in.
        Platform.runLater(() -> (regField.getText().isEmpty() ? regField : passField).requestFocus());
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
                Message reply = sendLogin(host, reg, pass);

                if (reply.getType() == MessageType.LOGIN_OK) {
                    Session.user = (UserInfo) reply.getPayload();
                } else {
                    Session.user = null;
                }

                // UI changes from a background thread must go through Platform.runLater().
                Platform.runLater(() -> {
                    if (reply.getType() == MessageType.LOGIN_OK) {
                        UserInfo info = (UserInfo) reply.getPayload();
                        PREFS.put(PREF_REG, reg);
                        PREFS.put(PREF_SERVER, host);
                        showAfterLogin(info);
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

    // Sends the login request. One connection serves the whole session: it is created on first use and
    // reused for retries. If the server dropped a reused connection (it does that after too many wrong
    // passwords, or if it restarted), this quietly reconnects once instead of reporting a false error.
    private Message sendLogin(String host, String reg, String pass) throws Exception {
        // If the user changed the server address since the last attempt, start over with a new connection.
        if (Session.connection != null && !Session.connection.getHost().equals(host)) {
            Session.connection.close();
            Session.connection = null;
        }

        boolean reused = Session.connection != null;
        if (!reused) {
            Session.connection = new ServerConnection(host);
        }

        Message login = new Message(MessageType.LOGIN, new LoginRequest(reg, pass));
        try {
            return Session.connection.request(login);
        } catch (java.io.IOException e) {
            if (!reused) {
                throw e;
            }
            Session.connection.close();
            Session.connection = new ServerConnection(host);
            return Session.connection.request(login);
        }
    }

    // An account with a temporary password goes straight to the change-password screen.
    // The server refuses everything else for such an account anyway.
    private void showAfterLogin(UserInfo info) {
        if (info.isMustChangePassword()) {
            showChangePassword(info, true);
        } else {
            showMain(info);
        }
    }

    private void showMain(UserInfo info) {
        Scene main = MainWindow.create(info, this::logout, () -> showChangePassword(info, false));
        IdleLogout.watch(main, IDLE_MINUTES, this::idleLogout);
        stage.setScene(main);
    }

    // The connection to the server was lost, or the server ended this session (for example because the
    // account was deactivated). Either way the user is back at the login screen, with the reason shown.
    private void sessionEnded() {
        logout();
        setStatus("You were signed out because the connection to the server was lost or your session was ended. "
                + "Please log in again.", true);
    }

    private void idleLogout() {
        logout();
        setStatus("You were signed out after " + IDLE_MINUTES + " minutes without activity.", true);
    }

    private void showChangePassword(UserInfo info, boolean forced) {
        stage.setScene(ChangePasswordView.create(
                info,
                forced,
                updated -> {
                    Session.user = updated;
                    showMain(updated);
                },
                forced ? this::logout : () -> showMain(info)));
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
        showPassword.setSelected(false);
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