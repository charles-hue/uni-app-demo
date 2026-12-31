package com.uniapp.server.net;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Who is connected right now. Its job is to let the server end a person's open sessions at once,
// for example when an account is deactivated, instead of waiting for them to log in again.
// A person can be logged in from more than one window, so each registration number maps to a set.
public class SessionRegistry {

    private static final Map<String, Set<ClientHandler>> sessions = new HashMap<>();

    public static synchronized void register(String regNo, ClientHandler handler) {
        sessions.computeIfAbsent(regNo, k -> new HashSet<>()).add(handler);
    }

    public static synchronized void unregister(String regNo, ClientHandler handler) {
        Set<ClientHandler> set = sessions.get(regNo);
        if (set == null) {
            return;
        }
        set.remove(handler);
        if (set.isEmpty()) {
            sessions.remove(regNo);
        }
    }

    // Closes every open connection of this person. Returns how many were closed.
    public static synchronized int closeSessionsFor(String regNo) {
        Set<ClientHandler> set = sessions.get(regNo);
        if (set == null) {
            return 0;
        }
        List<ClientHandler> copy = new ArrayList<>(set);
        for (ClientHandler handler : copy) {
            handler.forceClose();
        }
        return copy.size();
    }
}