package com.uniapp.common.message;

import java.io.Serializable;

// Everything needed to register a student. The reg number and the temporary password are made by the server.
public class RegisterStudentRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String name;
    private final String track;
    private final Integer semester;

    public RegisterStudentRequest(String name, String track, Integer semester) {
        this.name = name;
        this.track = track;
        this.semester = semester;
    }

    public String getName() {return name;}

    public String getTrack() {return track;}

    public Integer getSemester() {return semester;}
}