package com.uniapp.server.dao;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Sorts;
import com.uniapp.server.config.DBConnection;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

// The audit log: a permanent record of who did what, to whom, and when.
// Entries are only ever added, never edited or deleted by the application.
public class AuditDAO {

    private static final int MAX_FIELD_LENGTH = 200;

    private final MongoCollection<Document> col = DBConnection.getDatabase().getCollection("audit");

    public void log(String actor, String action, String target, String detail) {
        try {
            col.insertOne(new Document("time", System.currentTimeMillis())
                    .append("actor", clip(actor))
                    .append("action", clip(action))
                    .append("target", clip(target))
                    .append("detail", clip(detail)));
        } catch (RuntimeException e) {
            // A failure to write the log must not break the action being logged.
            System.out.println("Could not write audit entry: " + e);
        }
    }

    // Newest first.
    public List<Document> findRecent(int limit) {
        return col.find().sort(Sorts.descending("time")).limit(limit).into(new ArrayList<>());
    }

    // Typed text (a mistyped reg number, say) is cut to a sensible length before it is stored.
    private static String clip(String text) {
        if (text == null) return "";
        return text.length() <= MAX_FIELD_LENGTH ? text : text.substring(0, MAX_FIELD_LENGTH);
    }
}