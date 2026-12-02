package com.uniapp.server.dao;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.uniapp.common.model.Announcement;
import com.uniapp.server.config.DBConnection;
import org.bson.Document;
import org.bson.types.ObjectId;

import java.util.ArrayList;
import java.util.List;

public class AnnouncementDAO {
    private final MongoCollection<Document> col = DBConnection.getDatabase().getCollection("announcements");

    // track and semester are the audience. null means "everyone" for that part, so they are only stored when set.
    public void insert(String title, String body, String authorName, String authorRegNo,
                       String track, Integer semester, long createdAt) {
        Document doc = new Document("title", title)
                .append("body", body)
                .append("authorName", authorName)
                .append("authorRegNo", authorRegNo)
                .append("createdAt", createdAt);

        if (track != null) doc.append("track", track);
        if (semester != null) doc.append("semester", semester);

        col.insertOne(doc);
    }

    // The raw document, so the handler can check who wrote it. Returns null if the id is bad or not found.
    public Document findDocById(String id) {
        if (id == null || !ObjectId.isValid(id)) return null;
        return col.find(Filters.eq("_id", new ObjectId(id))).first();
    }

    // Only the wording can be edited. The author, the audience and the original time stay as they were.
    public void updateText(String id, String title, String body, long editedAt) {
        if (id == null || !ObjectId.isValid(id)) return;
        col.updateOne(Filters.eq("_id", new ObjectId(id)),
                Updates.combine(
                        Updates.set("title", title),
                        Updates.set("body", body),
                        Updates.set("editedAt", editedAt)));
    }

    public void deleteById(String id) {
        if (id == null || !ObjectId.isValid(id)) return;
        col.deleteOne(Filters.eq("_id", new ObjectId(id)));
    }

    // Newest first. Fields missing from older documents (track, semester, authorRegNo, editedAt)
    // simply come back as null, or 0 for editedAt.
    public List<Announcement> findAll() {
        List<Announcement> result = new ArrayList<>();
        for (Document d : col.find().sort(Sorts.descending("createdAt"))) {
            result.add(new Announcement(
                    d.getObjectId("_id").toHexString(),
                    d.getString("title"),
                    d.getString("body"),
                    d.getString("authorName"),
                    d.getString("authorRegNo"),
                    d.getString("track"),
                    d.getInteger("semester"),
                    d.getLong("createdAt"),
                    d.get("editedAt", 0L)
            ));
        }
        return result;
    }
}