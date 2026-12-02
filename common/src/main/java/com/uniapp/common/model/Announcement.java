package com.uniapp.common.model;

import java.io.Serializable;

public class Announcement implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String id;
    private final String title;
    private final String body;
    private final String authorName;
    private final String authorRegNo;
    private final String track;
    private final Integer semester;
    private final long createdAt;
    private final long editedAt; // 0 means it has never been edited

    public Announcement(String id, String title, String body,
                        String authorName, String authorRegNo,
                        String track, Integer semester,
                        long createdAt, long editedAt) {
        this.id = id;
        this.title = title;
        this.body = body;
        this.authorName = authorName;
        this.authorRegNo = authorRegNo;
        this.track = track;
        this.semester = semester;
        this.createdAt = createdAt;
        this.editedAt = editedAt;
    }

    public String getId() {return id;}

    public String getTitle() {return title;}

    public String getBody() {return body;}

    public String getAuthorName() {return authorName;}

    public String getAuthorRegNo() {return authorRegNo;}

    public String getTrack() {return track;}

    public Integer getSemester() {return semester;}

    public long getCreatedAt() {return createdAt;}

    public long getEditedAt() {return editedAt;}

    // The audience rule: should this student see this announcement?
    public boolean matches(UserInfo user) {
        if (track == null) return true;                          // for everyone
        if (!track.equals(user.getTrack())) return false;        // wrong track
        return semester == null || semester.equals(user.getSemester());
    }
}