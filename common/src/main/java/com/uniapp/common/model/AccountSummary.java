package com.uniapp.common.model;

import java.io.Serializable;

// One line of the accounts list that an admin sees. It never contains a password or a hash.
public class AccountSummary implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String regNo;
    private final String name;
    private final Role role;
    private final String track;
    private final Integer semester;
    private final boolean active;
    private final boolean mustChangePassword;

    public AccountSummary(String regNo, String name, Role role, String track, Integer semester,
                          boolean active, boolean mustChangePassword) {
        this.regNo = regNo;
        this.name = name;
        this.role = role;
        this.track = track;
        this.semester = semester;
        this.active = active;
        this.mustChangePassword = mustChangePassword;
    }

    public String getRegNo() {return regNo;}

    public String getName() {return name;}

    public Role getRole() {return role;}

    public String getTrack() {return track;}

    public Integer getSemester() {return semester;}

    public boolean isActive() {return active;}

    public boolean isMustChangePassword() {return mustChangePassword;}
}