package com.uniapp.common.message;

import java.io.Serializable;

public class LoginRequest implements Serializable {

    private static final long serialVersionUID = 1L;
    private final String regNo;
    private final    String password;

    public LoginRequest(String regNo, String password) {
        this.regNo = regNo;
        this.password = password;
    }

    public String getRegNo() {
        return regNo;
    }

    public String getPassword() {
        return password;
    }
}
