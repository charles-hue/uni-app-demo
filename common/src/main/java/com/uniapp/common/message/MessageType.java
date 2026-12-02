package com.uniapp.common.message;

public enum MessageType {
    // Login
    LOGIN,
    LOGIN_OK,
    LOGIN_FAIL,

    // Announcements
    POST_ANNOUNCEMENT,
    ANNOUNCEMENT_POSTED,
    GET_ANNOUNCEMENTS,
    ANNOUNCEMENT_LIST,
    EDIT_ANNOUNCEMENT,
    ANNOUNCEMENT_EDITED,
    DELETE_ANNOUNCEMENT,
    ANNOUNCEMENT_DELETED,

    // Attendance
    GET_MY_COURSES,
    COURSE_LIST,
    OPEN_ATTENDANCE,
    ATTENDANCE_OPENED,
    CHECK_IN,
    CHECKIN_OK,
    CLOSE_ATTENDANCE,
    ATTENDANCE_CLOSED,
    GET_SESSION_RECORDS,
    SESSION_RECORDS,

    // Any request the server refuses or cannot complete
    ERROR
}