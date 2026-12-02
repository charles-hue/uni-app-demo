package com.uniapp.server.dao;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.uniapp.server.config.DBConnection;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

public class UserDAO {

    public final MongoCollection<Document> users =
            DBConnection.getDatabase().getCollection("users");

    public Document findByRegNo(String regNo) {
        String normalized = regNo.trim().toUpperCase(java.util.Locale.ROOT);
        return users.find(Filters.eq("regNo", normalized)).first();
    }

    // Used to work out who was absent. Enrollment is decided by CourseDAO.isEnrolled, not here.
    public List<Document> findAllStudents() {
        return users.find(Filters.eq("role", "STUDENT")).into(new ArrayList<>());
    }

    public void insert(Document user) {
        users.insertOne(user);
    }

    public long count() {
        return users.countDocuments();
    }
}