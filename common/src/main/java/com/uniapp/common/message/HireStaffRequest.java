package com.uniapp.common.message;

import com.uniapp.common.model.Role;

import java.io.Serializable;

// A new staff member's name and role. Their permissions are NOT part of the request: the server decides
// them from the role, so a client can never ask for more than the role allows.
public class HireStaffRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String name;
    private final Role role;

    public HireStaffRequest(String name, Role role) {
        this.name = name;
        this.role = role;
    }

    public String getName() {return name;}

    public Role getRole() {return role;}
}