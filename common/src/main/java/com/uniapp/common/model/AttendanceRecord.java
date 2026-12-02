package com.uniapp.common.model;

import java.io.Serializable;

public class AttendanceRecord implements Serializable {

    public static final long serialVersionUID = 1L;

    public enum Status { PRESENT, LATE, ABSENT }

    private final String regNo;
    private final String name;
    private final Status status;
    private final long time;

    public AttendanceRecord(String regNo, String name, Status status, long time) {
        this.regNo = regNo;
        this.name = name;
        this.status = status;
        this.time = time;
    }

    public String getRegNo() {return regNo;}

    public String getName() {return name;}

    public Status getStatus() {return status;}

    public long getTime() {return time;}
}
