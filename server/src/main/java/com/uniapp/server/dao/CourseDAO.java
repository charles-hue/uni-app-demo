package com.uniapp.server.dao;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.uniapp.server.config.DBConnection;
import org.bson.Document;
import org.bson.types.ObjectId;

import java.util.ArrayList;
import java.util.List;

public class CourseDAO {

    private final MongoCollection<Document> courses = DBConnection.getDatabase().getCollection("courses");

    public List<Document> findByInstructor(String regNo) {
        return courses.find(Filters.eq("instructor", regNo)).into(new ArrayList<>());
    }

    public Document findById(String id) {
        if (id == null || !ObjectId.isValid(id)) return null;
        return courses.find(Filters.eq("_id", new ObjectId(id))).first();
    }

    // THE enrollment rule, in one place. A student belongs to a course when their track and semester
    // match any one of the course's audiences. Check-in and the absentee list both use this method,
    // so they can never disagree. Exceptions (retakes and so on) would be added here and nowhere else.
    public static boolean isEnrolled(String track, Integer semester, Document course) {
        if (track == null || semester == null || course == null) return false;

        List<Document> audiences = course.getList("audiences", Document.class);
        if (audiences == null) return false;

        for (Document a : audiences) {
            if (track.equals(a.getString("track")) && semester.equals(a.getInteger("semester"))) {
                return true;
            }
        }
        return false;
    }
}