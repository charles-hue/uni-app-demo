package com.uniapp.common.message;

import java.io.Serializable;

// Switch an account off (false) or back on (true).
public class SetActiveRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String regNo;
    private final boolean active;

    public SetActiveRequest(String regNo, boolean active) {
        this.regNo = regNo;
        this.active = active;
    }

    public String getRegNo() {return regNo;}

    public boolean isActive() {return active;}
}