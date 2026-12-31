package com.uniapp.server;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.IndexOptions;
import com.mongodb.client.model.Indexes;
import com.uniapp.common.model.Catalog;
import com.uniapp.server.config.DBConnection;
import com.uniapp.server.dao.AttendanceDAO;
import com.uniapp.common.model.Role;
import com.uniapp.server.security.RolePermissions;
import org.bson.Document;
import org.mindrot.jbcrypt.BCrypt;

import java.util.List;
import java.util.Scanner;

// Resets the demo database to a known clean state, in one step.
// Run it before a demo, or any time the data gets messy. It is a separate program from ServerMain.
public class SeedData {

    // Every demo account uses this password. It is stored hashed, like any real password.
    private static final String PASSWORD = "pass123";

    public static void main(String[] args) {
        System.out.println("This DELETES all users, courses, announcements and attendance data");
        System.out.println("and replaces them with fresh demo data.");
        System.out.println("Type RESET and press Enter to continue, or anything else to cancel:");

        Scanner in = new Scanner(System.in);
        if (!in.hasNextLine() || !"RESET".equals(in.nextLine().trim())) {
            System.out.println("Cancelled. Nothing was changed.");
            System.exit(0);
        }

        MongoDatabase db = DBConnection.getDatabase();

        for (String name : List.of("users", "courses", "announcements",
                "attendance_sessions", "attendance_records", "audit", "counters")) {
            db.getCollection(name).drop();
        }

        // The database itself rejects duplicates, so none of these can ever be created twice.
        MongoCollection<Document> users = db.getCollection("users");
        users.createIndex(Indexes.ascending("regNo"), new IndexOptions().unique(true));
        AttendanceDAO.ensureIndexes();

        // One hash, reused: it still verifies the same password for every account.
        String hash = BCrypt.hashpw(PASSWORD, BCrypt.gensalt());

        // The two tracks come from Catalog, so seed data always matches what the app offers.
        String trackA = Catalog.TRACKS.get(0);
        String trackB = Catalog.TRACKS.get(1);

        // Staff. Reg numbers are stored uppercase, because login upper-cases what is typed.
        users.insertMany(List.of(
                staff(hash, "MGR/01", "Demo Manager", "MANAGER"),
                staff(hash, "CNS/01", "Demo Counsellor", "COUNSELLOR"),
                staff(hash, "INS/01", "Demo Instructor", "INSTRUCTOR"),
                staff(hash, "INS/02", "Second Instructor", "INSTRUCTOR"),
                staff(hash, "MNT/01", "Demo Maintenance", "MAINTENANCE")
        ));

        // Students: two tracks, a couple of semesters, enough variety to show enrollment and filtering.
        users.insertMany(List.of(
                student(hash, "STU/001", "Student One", trackA, 1, false),
                student(hash, "STU/002", "Student Two", trackA, 2, false),
                student(hash, "STU/003", "Student Three", trackB, 1, false),
                student(hash, "STU/004", "Student Four", trackA, 1, false),
                student(hash, "STU/005", "Student Five", trackB, 1, false),
                student(hash, "STU/006", "Student Six", trackB, 2, true)
        ));

        // Courses. A course belongs to a student when the student's track and semester match one audience.
        // Foundation Programming is shared by two tracks.
        db.getCollection("courses").insertMany(List.of(
                course("Foundation Programming", "INS/01",
                        audience(trackA, 1), audience(trackB, 1)),
                course("Databases", "INS/01",
                        audience(trackA, 2)),
                course("Statistics Basics", "INS/02",
                        audience(trackB, 2))
        ));

        // Two sample announcements so the board is not empty when the demo starts.
        long now = System.currentTimeMillis();
        db.getCollection("announcements").insertMany(List.of(
                new Document("title", "Welcome to Crosscheck")
                        .append("body", "This is the branch announcement board. Instructors, counsellors "
                                + "and the manager can post here, and you only see what is meant for you.")
                        .append("authorName", "Demo Manager")
                        .append("authorRegNo", "MGR/01")
                        .append("createdAt", now - 120_000L),
                new Document("title", "Foundation Programming: bring your laptops")
                        .append("body", "Tomorrow's session is a practical. Please bring your laptops.")
                        .append("authorName", "Demo Instructor")
                        .append("authorRegNo", "INS/01")
                        .append("track", trackA)
                        .append("semester", 1)
                        .append("createdAt", now - 60_000L)
        ));

        System.out.println();
        System.out.println("Done. Demo accounts (password for all: " + PASSWORD + "):");
        System.out.println("  MGR/01  manager        CNS/01  counsellor");
        System.out.println("  INS/01  instructor     INS/02  instructor");
        System.out.println("  MNT/01  maintenance");
        System.out.println("  STU/001 .. STU/006  students");
        System.out.println("  STU/006 starts with a temporary password, so it must be changed at first login.");
        System.exit(0); // the database connection keeps the program alive otherwise
    }

    // Permissions come from RolePermissions, the same table the server uses when it hires someone.
    private static Document staff(String hash, String regNo, String name, String role) {
        return new Document("regNo", regNo)
                .append("name", name)
                .append("passwordHash", hash)
                .append("role", role)
                .append("permissions", RolePermissions.forRole(Role.valueOf(role)))
                .append("active", true)
                .append("mustChangePassword", false);
    }

    // mustChange = true makes an account start with a temporary password, which the server forces
    // the person to replace at their first login.
    private static Document student(String hash, String regNo, String name, String track, int semester,
                                    boolean mustChange) {
        return new Document("regNo", regNo)
                .append("name", name)
                .append("passwordHash", hash)
                .append("role", "STUDENT")
                .append("track", track)
                .append("semester", semester)
                .append("active", true)
                .append("mustChangePassword", mustChange);
    }

    private static Document audience(String track, int semester) {
        return new Document("track", track).append("semester", semester);
    }

    private static Document course(String name, String instructor, Document... audiences) {
        return new Document("name", name)
                .append("instructor", instructor)
                .append("audiences", List.of(audiences));
    }
}