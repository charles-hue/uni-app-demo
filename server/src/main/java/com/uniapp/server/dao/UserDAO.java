package com.uniapp.server.dao;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.uniapp.server.config.DBConnection;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;

public class UserDAO {

    public final MongoCollection<Document> users =
            DBConnection.getDatabase().getCollection("users");

    // One running number per prefix and year, kept in the database.
    private final MongoCollection<Document> counters =
            DBConnection.getDatabase().getCollection("counters");

    public Document findByRegNo(String regNo) {
        String normalized = regNo.trim().toUpperCase(java.util.Locale.ROOT);
        return users.find(Filters.eq("regNo", normalized)).first();
    }

    // Used to work out who was absent. Enrollment is decided by CourseDAO.isEnrolled, not here.
    public List<Document> findAllStudents() {
        return users.find(Filters.eq("role", "STUDENT")).into(new ArrayList<>());
    }

    // Stores a new password hash, clears the temporary-password flag, and records when it happened.
    public void updatePassword(String regNo, String passwordHash) {
        users.updateOne(Filters.eq("regNo", regNo),
                Updates.combine(
                        Updates.set("passwordHash", passwordHash),
                        Updates.set("mustChangePassword", false),
                        Updates.set("passwordChangedAt", System.currentTimeMillis())));
    }

    // The next registration number, for example STU/2026/0001. The counter is increased inside the
    // database in one step, so two admins registering at the same moment can never get the same number.
    public String nextRegNo(String prefix, int year) {
        Document counter = counters.findOneAndUpdate(
                Filters.eq("_id", prefix + "-" + year),
                Updates.inc("seq", 1),
                new FindOneAndUpdateOptions().upsert(true).returnDocument(ReturnDocument.AFTER));
        return String.format("%s/%d/%04d", prefix, year, counter.getInteger("seq"));
    }

    // Accounts with any of these roles, in a steady order.
    public List<Document> findByRoles(List<String> roles) {
        return users.find(Filters.in("role", roles))
                .sort(Sorts.ascending("role", "regNo")).into(new ArrayList<>());
    }

    public void setActive(String regNo, boolean active) {
        users.updateOne(Filters.eq("regNo", regNo), Updates.set("active", active));
    }

    // An admin's reset: a new temporary password that must be changed at the next login.
    public void resetPassword(String regNo, String passwordHash) {
        users.updateOne(Filters.eq("regNo", regNo),
                Updates.combine(
                        Updates.set("passwordHash", passwordHash),
                        Updates.set("mustChangePassword", true),
                        Updates.set("passwordChangedAt", System.currentTimeMillis())));
    }

    public void insert(Document user) {
        users.insertOne(user);
    }

    public long count() {
        return users.countDocuments();
    }
}