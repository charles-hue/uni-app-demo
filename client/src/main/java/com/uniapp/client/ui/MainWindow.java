package com.uniapp.client.ui;

import com.uniapp.common.model.UserInfo;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;

// The screen shown after login: a header with the user's name and role, and one tab per feature.
public class MainWindow {

    public static Scene create(UserInfo user, Runnable onLogout) {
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

        Button logout = new Button("Logout");
        logout.getStyleClass().add("danger");
        logout.setOnAction(e -> onLogout.run());

        HBox header = new HBox(10, who, spacer, themeButton, logout);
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

        TabPane tabs = new TabPane(announcements, attendance);
        VBox.setVgrow(tabs, Priority.ALWAYS);

        VBox root = new VBox(header, tabs);
        Scene scene = new Scene(root, 800, 560);
        Theme.apply(scene);
        return scene;
    }
}