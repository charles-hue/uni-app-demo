package com.uniapp.client.net;

import com.uniapp.common.model.UserInfo;
import javafx.application.Platform;

// Holds the one open connection and the logged-in user for this client process.
// volatile because background threads write these and the UI thread reads them.
public class Session {
    public static volatile ServerConnection connection; // null until first connect
    public static volatile UserInfo user;               // null until login succeeds

    // What to do when the connection is lost while someone is logged in. ClientMain fills this in at start-up.
    public static volatile Runnable onConnectionLost;

    // Every screen calls this when a request fails, instead of showing its own message.
    //
    // Several tabs can fail in the same moment, so the first caller sets user to null and the rest do nothing.
    // That also stops every tab's refresh timer, because they stop themselves when user is null.
    // If nobody is logged in (a failed login, or a logout in progress) there is nothing to end, so it does nothing.
    //
    // This runs on a background thread, so the screen change itself is handed to the screen thread.
    public static synchronized void connectionLost() {
        if (user == null) {
            return;
        }
        user = null;

        Runnable handler = onConnectionLost;
        if (handler != null) {
            Platform.runLater(handler);
        }
    }
}