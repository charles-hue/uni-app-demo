package com.uniapp.server.dao;

import com.mongodb.ErrorCategory;
import com.mongodb.MongoWriteException;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.uniapp.server.config.DBConnection;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

public class AttendanceDAO {

    private final MongoCollection<Document> sessions =
            DBConnection.getDatabase().getCollection("attendance_sessions");
    private final MongoCollection<Document> records =
            DBConnection.getDatabase().getCollection("attendance_records");

    // Run once at server start. The database itself rejects a second record for the same
    // (session, student) pair, even if two requests arrive at the same instant.
    public static void ensureIndexes() {
        DBConnection.getDatabase().getCollection("attendance_records")
                .createIndex(Indexes.ascending("sessionId", "regNo"), new IndexOptions().unique(true));
    }

    // An instructor runs one session at a time: opening a new one closes their previous ones.
    public void openSession(String courseId, String instructorRegNo, String code,
                            int lateAfterMinutes, int closeAfterMinutes, long openedAt) {
        closeInstructorSessions(instructorRegNo);

        sessions.insertOne(new Document("courseId", courseId)
                .append("instructor", instructorRegNo)
                .append("code", code)
                .append("openedAt", openedAt)
                .append("lateAfterMinutes", lateAfterMinutes)
                .append("closeAfterMinutes", closeAfterMinutes)
                .append("status", "OPEN"));
    }

    public void closeInstructorSessions(String instructorRegNo) {
        sessions.updateMany(
                Filters.and(Filters.eq("instructor", instructorRegNo), Filters.eq("status", "OPEN")),
                Updates.set("status", "CLOSED"));
    }

    public boolean codeInUse(String code) {
        return findOpenSessionByCode(code) != null;
    }

    public Document findOpenSessionByCode(String code) {
        return sessions.find(Filters.and(Filters.eq("code", code), Filters.eq("status", "OPEN"))).first();
    }

    public Document findLatestSession(String instructorRegNo) {
        return sessions.find(Filters.eq("instructor", instructorRegNo))
                .sort(Sorts.descending("openedAt")).first();
    }

    // A session counts as closed if it was closed by hand OR its time has run out.
    public static boolean isClosed(Document session, long now) {
        if ("CLOSED".equals(session.getString("status"))) return true;
        long closeAt = session.getLong("openedAt") + session.getInteger("closeAfterMinutes") * 60_000L;
        return now > closeAt;
    }

    // Returns false if this student already has a record for this session.
    public boolean addRecord(String sessionId, String regNo, String name, String status, long time) {
        try {
            records.insertOne(new Document("sessionId", sessionId)
                    .append("regNo", regNo)
                    .append("name", name)
                    .append("status", status)
                    .append("time", time));
            return true;
        } catch (MongoWriteException e) {
            if (e.getError().getCategory() == ErrorCategory.DUPLICATE_KEY) {
                return false;
            }
            throw e;
        }
    }

    public List<Document> findRecords(String sessionId) {
        return records.find(Filters.eq("sessionId", sessionId))
                .sort(Sorts.ascending("time")).into(new ArrayList<>());
    }
}