package com.uniapp.server.net;

import com.uniapp.common.message.*;
import com.uniapp.common.model.*;
import com.uniapp.server.dao.AnnouncementDAO;
import com.uniapp.server.dao.AttendanceDAO;
import com.uniapp.server.dao.CourseDAO;
import com.uniapp.server.dao.UserDAO;
import org.bson.Document;
import org.mindrot.jbcrypt.BCrypt;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class ClientHandler implements Runnable {

    private static final Random RANDOM = new Random();

    private static final int MAX_TITLE_LENGTH = 120;
    private static final int MAX_BODY_LENGTH = 2000;

    private final Socket socket;
    private final UserDAO userDAO = new UserDAO();
    private final AnnouncementDAO announcementDAO = new AnnouncementDAO();
    private final CourseDAO courseDAO = new CourseDAO();
    private final AttendanceDAO attendanceDAO = new AttendanceDAO();

    // null until a login succeeds. Only this handler's own thread touches it.
    private UserInfo currentUser = null;

    public ClientHandler(Socket socket) {
        this.socket = socket;
    }

    @Override
    public void run() {
        try {
            // Streams are created once, outside the loop. Output first, then flush, then input.
            ObjectOutputStream out = new ObjectOutputStream(socket.getOutputStream());
            out.flush();
            ObjectInputStream in = new ObjectInputStream(socket.getInputStream());

            while (true) {
                Message m = (Message) in.readObject();
                System.out.println("Received: " + m.getType());

                Message reply;
                try {
                    reply = handle(m);
                } catch (RuntimeException e) {
                    // A bug or bad data in one request must not kill the connection.
                    System.out.println("Error handling " + m.getType() + ": " + e);
                    reply = new Message(MessageType.ERROR, "Server error");
                }

                out.writeObject(reply);
                out.flush();
                out.reset(); // forget previously sent objects so changed data is never served stale
            }
        } catch (EOFException e) {
            System.out.println("Client disconnected");
        } catch (IOException | ClassNotFoundException e) {
            System.out.println("Connection error: " + e.getMessage());
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    // Every request goes through here. Login is the only thing allowed before the gate.
    // New features add their own branch AFTER the gate.
    private Message handle(Message m) {
        if (m.getType() == MessageType.LOGIN) {
            return handleLogin(m);
        }

        // The login gate: nothing below runs for a client that has not logged in.
        if (currentUser == null) {
            return new Message(MessageType.ERROR, "Not logged in");
        }

        switch (m.getType()) {
            case POST_ANNOUNCEMENT:   return handlePostAnnouncement(m);
            case GET_ANNOUNCEMENTS:   return handleGetAnnouncements();
            case EDIT_ANNOUNCEMENT:   return handleEditAnnouncement(m);
            case DELETE_ANNOUNCEMENT: return handleDeleteAnnouncement(m);
            case GET_MY_COURSES:      return handleGetMyCourses();
            case OPEN_ATTENDANCE:     return handleOpenAttendance(m);
            case CHECK_IN:            return handleCheckIn(m);
            case CLOSE_ATTENDANCE:    return handleCloseAttendance();
            case GET_SESSION_RECORDS: return handleGetSessionRecords();
            default:                  return new Message(MessageType.ERROR, "Unknown message type");
        }
    }

    // ---------------------------------------------------------------- announcements

    // The server checks the text itself. The client's checks are only a convenience.
    // Returns a description of the problem, or null if the text is fine.
    private static String checkText(String title, String body) {
        if (title == null || title.isBlank() || body == null || body.isBlank()) {
            return "Title and message are required";
        }
        if (title.length() > MAX_TITLE_LENGTH) return "Title is too long";
        if (body.length() > MAX_BODY_LENGTH) return "Message is too long";
        return null;
    }

    private Message handlePostAnnouncement(Message m) {
        if (!currentUser.hasPermission("POST_ANNOUNCEMENT")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        Announcement a = (Announcement) m.getPayload();

        String problem = checkText(a.getTitle(), a.getBody());
        if (problem != null) {
            return new Message(MessageType.ERROR, problem);
        }

        // The poster chooses the title, body and audience. The author and the time always come from the server.
        announcementDAO.insert(a.getTitle().trim(), a.getBody().trim(),
                currentUser.getName(), currentUser.getRegNo(),
                a.getTrack(), a.getSemester(),
                System.currentTimeMillis());

        return new Message(MessageType.ANNOUNCEMENT_POSTED, "Posted");
    }

    // Students only receive announcements addressed to them. Everyone else receives everything.
    // Filtering here, on the server, means a student's machine never even gets the other announcements.
    private Message handleGetAnnouncements() {
        ArrayList<Announcement> visible = new ArrayList<>();

        for (Announcement a : announcementDAO.findAll()) {
            if (currentUser.getRole() != Role.STUDENT || a.matches(currentUser)) {
                visible.add(a);
            }
        }

        return new Message(MessageType.ANNOUNCEMENT_LIST, visible);
    }

    // Only the author can change the wording of an announcement, and only while they can still post.
    // The author comes from what the server stored when it was posted, never from the client.
    private Message handleEditAnnouncement(Message m) {
        if (!currentUser.hasPermission("POST_ANNOUNCEMENT")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        Announcement edited = (Announcement) m.getPayload();

        String problem = checkText(edited.getTitle(), edited.getBody());
        if (problem != null) {
            return new Message(MessageType.ERROR, problem);
        }

        Document existing = announcementDAO.findDocById(edited.getId());
        if (existing == null) {
            return new Message(MessageType.ERROR, "Announcement not found");
        }
        if (!currentUser.getRegNo().equals(existing.getString("authorRegNo"))) {
            return new Message(MessageType.ERROR, "You can only edit your own announcements");
        }

        announcementDAO.updateText(edited.getId(), edited.getTitle().trim(), edited.getBody().trim(),
                System.currentTimeMillis());
        return new Message(MessageType.ANNOUNCEMENT_EDITED, "Saved");
    }

    // You may delete an announcement if you wrote it (and can still post), or if you hold the
    // moderator permission DELETE_ANY_ANNOUNCEMENT, which only the manager has.
    private Message handleDeleteAnnouncement(Message m) {
        boolean canPost = currentUser.hasPermission("POST_ANNOUNCEMENT");
        boolean isModerator = currentUser.hasPermission("DELETE_ANY_ANNOUNCEMENT");

        if (!canPost && !isModerator) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        String id = String.valueOf(m.getPayload());
        Document announcement = announcementDAO.findDocById(id);

        if (announcement == null) {
            return new Message(MessageType.ERROR, "Announcement not found");
        }

        boolean isAuthor = canPost && currentUser.getRegNo().equals(announcement.getString("authorRegNo"));
        if (!isAuthor && !isModerator) {
            return new Message(MessageType.ERROR, "You can only delete your own announcements");
        }

        announcementDAO.deleteById(id);
        return new Message(MessageType.ANNOUNCEMENT_DELETED, "Deleted");
    }

    // ---------------------------------------------------------------- attendance

    // The courses this instructor teaches, for the "open attendance" dropdown.
    private Message handleGetMyCourses() {
        if (!currentUser.hasPermission("OPEN_ATTENDANCE")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        ArrayList<CourseInfo> list = new ArrayList<>();
        for (Document c : courseDAO.findByInstructor(currentUser.getRegNo())) {
            list.add(new CourseInfo(c.getObjectId("_id").toHexString(), c.getString("name")));
        }
        return new Message(MessageType.COURSE_LIST, list);
    }

    private Message handleOpenAttendance(Message m) {
        if (!currentUser.hasPermission("OPEN_ATTENDANCE")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        OpenRequest req = (OpenRequest) m.getPayload();

        if (req.getCloseAfterMinutes() <= 0 || req.getLateAfterMinutes() < 0
                || req.getLateAfterMinutes() > req.getCloseAfterMinutes()) {
            return new Message(MessageType.ERROR, "Invalid times");
        }

        // An instructor can only open sessions for their own courses.
        Document course = courseDAO.findById(req.getCourseId());
        if (course == null || !currentUser.getRegNo().equals(course.getString("instructor"))) {
            return new Message(MessageType.ERROR, "Not your course");
        }

        // A 4-digit code that no other open session is using.
        String code;
        do {
            code = String.format("%04d", RANDOM.nextInt(10000));
        } while (attendanceDAO.codeInUse(code));

        attendanceDAO.openSession(req.getCourseId(), currentUser.getRegNo(), code,
                req.getLateAfterMinutes(), req.getCloseAfterMinutes(), System.currentTimeMillis());

        return new Message(MessageType.ATTENDANCE_OPENED, code);
    }

    private Message handleCheckIn(Message m) {
        if (currentUser.getRole() != Role.STUDENT) {
            return new Message(MessageType.ERROR, "Only students can check in");
        }

        String code = String.valueOf(m.getPayload()).trim();

        Document session = attendanceDAO.findOpenSessionByCode(code);
        if (session == null) {
            return new Message(MessageType.ERROR, "Invalid or closed code");
        }

        // The server's clock decides everything, so a client cannot fake being on time.
        long now = System.currentTimeMillis();
        if (AttendanceDAO.isClosed(session, now)) {
            return new Message(MessageType.ERROR, "This session has closed");
        }

        Document course = courseDAO.findById(session.getString("courseId"));
        if (!CourseDAO.isEnrolled(currentUser.getTrack(), currentUser.getSemester(), course)) {
            return new Message(MessageType.ERROR, "You are not enrolled in this course");
        }

        long elapsed = now - session.getLong("openedAt");
        long lateAfterMs = session.getInteger("lateAfterMinutes") * 60_000L;
        AttendanceRecord.Status status = elapsed <= lateAfterMs
                ? AttendanceRecord.Status.PRESENT
                : AttendanceRecord.Status.LATE;

        String sessionId = session.getObjectId("_id").toHexString();
        boolean saved = attendanceDAO.addRecord(sessionId, currentUser.getRegNo(),
                currentUser.getName(), status.name(), now);

        if (!saved) {
            return new Message(MessageType.ERROR, "You have already checked in");
        }

        return new Message(MessageType.CHECKIN_OK, course.getString("name") + " - " + status.name());
    }

    private Message handleCloseAttendance() {
        if (!currentUser.hasPermission("OPEN_ATTENDANCE")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        attendanceDAO.closeInstructorSessions(currentUser.getRegNo());
        return new Message(MessageType.ATTENDANCE_CLOSED, "Closed");
    }

    // Records for this instructor's most recent session. Absentees are only worked out once the
    // session is closed (by hand or by time), because before that "not yet" is not the same as "absent".
    private Message handleGetSessionRecords() {
        if (!currentUser.hasPermission("OPEN_ATTENDANCE")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        Document session = attendanceDAO.findLatestSession(currentUser.getRegNo());
        if (session == null) {
            return new Message(MessageType.ERROR, "No session yet");
        }

        String sessionId = session.getObjectId("_id").toHexString();
        ArrayList<AttendanceRecord> result = new ArrayList<>();
        Set<String> checkedIn = new HashSet<>();

        for (Document r : attendanceDAO.findRecords(sessionId)) {
            result.add(new AttendanceRecord(
                    r.getString("regNo"),
                    r.getString("name"),
                    AttendanceRecord.Status.valueOf(r.getString("status")),
                    r.getLong("time")));
            checkedIn.add(r.getString("regNo"));
        }

        if (AttendanceDAO.isClosed(session, System.currentTimeMillis())) {
            Document course = courseDAO.findById(session.getString("courseId"));

            for (Document s : userDAO.findAllStudents()) {
                String regNo = s.getString("regNo");
                if (!checkedIn.contains(regNo)
                        && CourseDAO.isEnrolled(s.getString("track"), s.getInteger("semester"), course)) {
                    result.add(new AttendanceRecord(regNo, s.getString("name"),
                            AttendanceRecord.Status.ABSENT, 0L));
                }
            }
        }

        return new Message(MessageType.SESSION_RECORDS, result);
    }

    // ---------------------------------------------------------------- login

    private Message handleLogin(Message m) {
        if (!(m.getPayload() instanceof LoginRequest)) {
            currentUser = null;
            return new Message(MessageType.ERROR, "Malformed login request");
        }

        LoginRequest req = (LoginRequest) m.getPayload();
        Document user = userDAO.findByRegNo(req.getRegNo());

        // Same message for "no such user" and "wrong password" on purpose.
        if (user == null) {
            currentUser = null;
            return new Message(MessageType.LOGIN_FAIL, "Invalid credentials");
        }

        String hash = user.getString("passwordHash");
        if (!BCrypt.checkpw(req.getPassword(), hash)) {
            currentUser = null;
            return new Message(MessageType.LOGIN_FAIL, "Invalid credentials");
        }

        List<String> perms = user.getList("permissions", String.class);
        if (perms == null) perms = new ArrayList<>(); // students have no field

        UserInfo info = new UserInfo(
                user.getString("regNo"),
                user.getString("name"),
                Role.valueOf(user.getString("role")),
                new ArrayList<>(perms),      // plain ArrayList is Serializable
                user.getString("track"),     // null for staff, fine
                user.getInteger("semester")  // null for staff, fine
        );

        currentUser = info;
        return new Message(MessageType.LOGIN_OK, info);
    }
}