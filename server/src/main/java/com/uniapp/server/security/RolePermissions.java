package com.uniapp.server.security;

import com.uniapp.common.model.Role;

import java.util.List;

// The one place that says which permissions each role gets. The server uses it when it creates an account,
// and SeedData uses it for the demo accounts, so the two can never drift apart.
// A client never chooses permissions: it can only ask for a role.
public class RolePermissions {

    public static List<String> forRole(Role role) {
        switch (role) {
            case MANAGER:
                return List.of("POST_ANNOUNCEMENT", "DELETE_ANY_ANNOUNCEMENT",
                        "REGISTER_STUDENTS", "MANAGE_STAFF", "VIEW_AUDIT");
            case COUNSELLOR:
                return List.of("POST_ANNOUNCEMENT", "REGISTER_STUDENTS");
            case INSTRUCTOR:
                return List.of("POST_ANNOUNCEMENT", "OPEN_ATTENDANCE");
            case MAINTENANCE:
            case STUDENT:
            default:
                return List.of();
        }
    }
}