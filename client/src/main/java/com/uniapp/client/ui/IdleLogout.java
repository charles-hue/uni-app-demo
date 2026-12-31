package com.uniapp.client.ui;

import com.uniapp.client.net.Session;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.scene.Scene;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.util.Duration;

// Signs the user out after a period with no mouse, keyboard or scroll activity.
// The tabs refresh themselves in the background, but that does not count as activity: only the person does.
//
// This protects an unattended computer. It runs on the client, so it is a convenience for the user,
// and it is not something the server relies on.
public class IdleLogout {

    private static final int CHECK_EVERY_SECONDS = 20;

    // Starts watching this scene. onIdle runs on the screen thread when the time is up.
    public static void watch(Scene scene, int minutes, Runnable onIdle) {
        long limitMillis = minutes * 60_000L;

        // Everything here runs on the screen thread, so a one-element array is enough to share the value.
        long[] lastActivity = {System.currentTimeMillis()};

        EventHandler<Event> touch = e -> lastActivity[0] = System.currentTimeMillis();
        scene.addEventFilter(MouseEvent.ANY, touch);
        scene.addEventFilter(KeyEvent.ANY, touch);
        scene.addEventFilter(ScrollEvent.ANY, touch);

        Timeline check = new Timeline();
        check.getKeyFrames().add(new KeyFrame(Duration.seconds(CHECK_EVERY_SECONDS), e -> {
            // Stop for good if the user has logged out, or this window has been replaced by another screen.
            if (Session.user == null || scene.getWindow() == null) {
                check.stop();
                return;
            }
            if (System.currentTimeMillis() - lastActivity[0] > limitMillis) {
                check.stop();
                onIdle.run();
            }
        }));
        check.setCycleCount(Timeline.INDEFINITE);
        check.play();
    }
}