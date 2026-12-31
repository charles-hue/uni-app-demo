package com.uniapp.common.model;

import java.io.Serializable;
import java.util.List;

public class UserInfo implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String regNo;
    private final String name;
    private final Role role;
    private final List<String> permissions;
    private final String track;
    private final Integer semester;
    private final boolean mustChangePassword;

    public UserInfo(
            String regNo, String name, Role role, List<String> permissions,
            String track, Integer semester, boolean mustChangePassword) {

        this.regNo = regNo;
        this.name = name;
        this.role = role;
        this.permissions = permissions;
        this.track = track;
        this.semester = semester;
        this.mustChangePassword = mustChangePassword;
    }

    public String getRegNo() {
        return regNo;
    }

    public String getName() {
        return name;
    }

    public Role getRole() {
        return role;
    }

    public List<String> getPermissions() {
        return permissions;
    }

    public String getTrack() {
        return track;
    }

    public Integer getSemester() {
        return semester;
    }

    // True while the account still has a temporary password. The server then refuses everything
    // except changing the password.
    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    public boolean hasPermission(String p) {
        return permissions.contains(p);
    }

    // UserInfo never changes after it is built, so "the same user, flag changed" is a new object.
    public UserInfo withMustChangePassword(boolean value) {
        return new UserInfo(regNo, name, role, permissions, track, semester, value);
    }
}