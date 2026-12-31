package com.uniapp.common.model;

import java.io.Serializable;

// What an admin is shown after creating an account or resetting a password: the reg number and a
// temporary password. The password is shown once, stored only as a hash, and must be changed at first login.
// There is deliberately no toString(), so the password can never end up in a log by accident.
public class TemporaryCredentials implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String regNo;
    private final String name;
    private final String temporaryPassword;

    public TemporaryCredentials(String regNo, String name, String temporaryPassword) {
        this.regNo = regNo;
        this.name = name;
        this.temporaryPassword = temporaryPassword;
    }

    public String getRegNo() {return regNo;}

    public String getName() {return name;}

    public String getTemporaryPassword() {return temporaryPassword;}
}