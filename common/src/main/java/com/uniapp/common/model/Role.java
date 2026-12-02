package com.uniapp.common.model;

// WHO you are in the branch. What you may DO is decided separately, by the permissions on your account.
public enum Role {
    STUDENT("Student"),
    INSTRUCTOR("Instructor"),
    COUNSELLOR("Counsellor"),
    MANAGER("Manager"),
    MAINTENANCE("Maintenance");

    private final String title;

    Role(String title) {
        this.title = title;
    }

    // The readable name shown in the interface.
    public String getTitle() {
        return title;
    }
}