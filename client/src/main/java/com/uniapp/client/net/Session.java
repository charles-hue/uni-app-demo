package com.uniapp.client.net;

import com.uniapp.client.net.ServerConnection;
import com.uniapp.common.model.UserInfo;

// Holds the one open connection and the logged-in user for this client process.
// volatile because background threads write these and the UI thread reads them.
public class Session {
    public static volatile ServerConnection connection; // null until first connect
    public static volatile UserInfo user;               // null until login succeeds
}