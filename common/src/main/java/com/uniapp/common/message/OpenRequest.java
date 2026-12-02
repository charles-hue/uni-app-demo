package com.uniapp.common.message;

import java.io.Serializable;

public class OpenRequest implements Serializable {

    public static final long serialVersionUID = 1L;

    private final String courseId;
    private final int lateAfterMinutes;
    private final int closeAfterMinutes;

    public OpenRequest(String courseId, int lateAfterMinutes, int closeAfterMinutes) {
        this.courseId = courseId;
        this.lateAfterMinutes = lateAfterMinutes;
        this.closeAfterMinutes = closeAfterMinutes;
    }

    public String getCourseId() {return courseId;}

    public int getLateAfterMinutes() {return lateAfterMinutes;}

    public int getCloseAfterMinutes() {return closeAfterMinutes;}
}
