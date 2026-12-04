package com.uniapp.client.ui;

import com.uniapp.common.model.Role;
import com.uniapp.common.model.UserInfo;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;

// The screen shown after login: a header with the user's name and role, and one tab per feature.
public class MainWindow {

    public static Scene create(UserInfo user, Runnable onLogout, Runnable onChangePassword) {
        // Header: who is logged in, then the theme switch and the logout button on the right.
        Label who = new Label(user.getName() + " (" + user.getRole().getTitle() + ")");
        who.setStyle("-fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button themeButton = new Button(Theme.switchLabel());
        themeButton.getStyleClass().add("secondary");
        themeButton.setOnAction(e -> {
            Theme.toggle(themeButton.getScene());
            themeButton.setText(Theme.switchLabel());
        });

        Button passwordButton = new Button("Password");
        passwordButton.getStyleClass().add("secondary");
        passwordButton.setOnAction(e -> onChangePassword.run());

        Button logout = new Button("Logout");
        logout.getStyleClass().add("danger");
        logout.setOnAction(e -> onLogout.run());

        HBox header = new HBox(10, who, spacer, themeButton, passwordButton, logout);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(10, 14, 10, 14));
        header.getStyleClass().add("app-header");

        // One object per tab, used both as the tab's content and for the polling switch below.
        AnnouncementsTab announcementsTab = new AnnouncementsTab();
        Tab announcements = new Tab("Announcements", announcementsTab);
        announcements.selectedProperty().addListener((obs, was, isNow) -> {
            if (isNow) announcementsTab.startAutoRefresh();
            else announcementsTab.stopAutoRefresh();
        });

        AttendanceTab attendanceTab = new AttendanceTab();
        Tab attendance = new Tab("Attendance", attendanceTab);
        attendance.selectedProperty().addListener((obs, was, isNow) -> {
            if (isNow) attendanceTab.startAutoRefresh();
            else attendanceTab.stopAutoRefresh();
        });

        announcements.setClosable(false);
        attendance.setClosable(false);

        TabPane tabs = new TabPane(announcements);

        // Attendance is for students (checking in) and instructors (running it). Nobody else has a use for it.
        if (user.getRole() == Role.STUDENT || user.hasPermission("OPEN_ATTENDANCE")) {
            tabs.getTabs().add(attendance);
        }

        // Admin tabs appear only for people whose account has the matching permission.
        // The server still checks every request, so a hidden tab is a convenience, not security.
        if (user.hasPermission("REGISTER_STUDENTS") || user.hasPermission("MANAGE_STAFF")) {
            AccountsTab accountsTab = new AccountsTab();
            Tab accounts = new Tab("Accounts", accountsTab);
            accounts.setClosable(false);
            accounts.selectedProperty().addListener((obs, was, isNow) -> {
                if (isNow) accountsTab.refresh();
            });
            tabs.getTabs().add(accounts);
        }
        if (user.hasPermission("VIEW_AUDIT")) {
            AuditTab auditTab = new AuditTab();
            Tab audit = new Tab("Audit log", auditTab);
            audit.setClosable(false);
            audit.selectedProperty().addListener((obs, was, isNow) -> {
                if (isNow) auditTab.refresh();
            });
            tabs.getTabs().add(audit);
        }
        VBox.setVgrow(tabs, Priority.ALWAYS);

        VBox root = new VBox(header, tabs);
        Scene scene = new Scene(root, 800, 560);
        Theme.apply(scene);
        return scene;
    }
}