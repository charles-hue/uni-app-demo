package com.uniapp.server.net;

import com.uniapp.common.message.*;
import com.uniapp.common.model.*;
import com.uniapp.server.dao.AnnouncementDAO;
import com.uniapp.server.dao.AttendanceDAO;
import com.uniapp.server.dao.AuditDAO;
import com.uniapp.server.dao.CourseDAO;
import com.uniapp.server.dao.UserDAO;
import com.uniapp.server.security.AccountRules;
import com.uniapp.server.security.LoginThrottle;
import com.uniapp.server.security.PasswordPolicy;
import com.uniapp.server.security.RolePermissions;
import com.uniapp.server.security.TempPassword;
import org.bson.Document;
import org.mindrot.jbcrypt.BCrypt;

import java.io.EOFException;
import java.io.IOException;
import java.io.InvalidClassException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.time.Year;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

public class ClientHandler implements Runnable {

    private static final Random RANDOM = new Random();

    // One throttle is shared by every client thread, so guessing is slowed down across connections.
    private static final LoginThrottle THROTTLE = new LoginThrottle();

    // A connection that gets this many logins wrong is dropped.
    private static final int MAX_FAILED_LOGINS_PER_CONNECTION = 10;

    // Checked when the reg number does not exist, so a missing account takes as long to reject as a
    // real one with a wrong password. Without this, response time would reveal which accounts exist.
    private static final String DUMMY_HASH = BCrypt.hashpw("not-a-real-password", BCrypt.gensalt());

    private static final int MAX_TITLE_LENGTH = 120;
    private static final int MAX_BODY_LENGTH = 2000;

    private final Socket socket;
    private final UserDAO userDAO = new UserDAO();
    private final AnnouncementDAO announcementDAO = new AnnouncementDAO();
    private final CourseDAO courseDAO = new CourseDAO();
    private final AuditDAO auditDAO = new AuditDAO();
    private final AttendanceDAO attendanceDAO = new AttendanceDAO();

    // null until a login succeeds. Only this handler's own thread touches it.
    private UserInfo currentUser = null;

    // The reg number this connection is registered under in the SessionRegistry (null if none).
    private String registeredAs = null;

    private int failedLogins = 0;
    private boolean closeAfterReply = false;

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

            // Only the classes a client is supposed to send may be built. Anything else is refused.
            in.setObjectInputFilter(ObjectFilters.forServer());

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

                if (closeAfterReply) {
                    break;
                }
            }
        } catch (EOFException e) {
            System.out.println("Client disconnected");
        } catch (InvalidClassException e) {
            // The allow-list refused an object, so this client sent something no real client sends.
            // The connection is dropped.
            System.out.println("Refused an unexpected object from a client: " + e.getMessage());
            audit("OBJECT_REFUSED", "", "A connection sent a class that is not allowed");
        } catch (IOException | ClassNotFoundException e) {
            System.out.println("Connection error: " + e.getMessage());
        } finally {
            unregisterSession();
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    // Called by the SessionRegistry to end this connection from outside, for example when the
    // account is deactivated. Closing the socket makes the read in run() fail, which ends the loop.
    public void forceClose() {
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    private void unregisterSession() {
        if (registeredAs != null) {
            SessionRegistry.unregister(registeredAs, this);
            registeredAs = null;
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

        // Changing the password is the one thing an account with a temporary password may do.
        if (m.getType() == MessageType.CHANGE_PASSWORD) {
            return handleChangePassword(m);
        }
        if (currentUser.isMustChangePassword()) {
            return new Message(MessageType.ERROR, "You must change your password first");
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
            case REGISTER_STUDENT:    return handleRegisterStudent(m);
            case HIRE_STAFF:          return handleHireStaff(m);
            case LIST_ACCOUNTS:       return handleListAccounts();
            case RESET_PASSWORD:      return handleResetPassword(m);
            case SET_ACCOUNT_ACTIVE:  return handleSetAccountActive(m);
            case GET_AUDIT:           return handleGetAudit();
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

    // ---------------------------------------------------------------- administration

    // Names are trimmed, and runs of spaces become one. Returns null if the name is not usable.
    private static String cleanName(String name) {
        if (name == null) return null;
        String cleaned = name.trim().replaceAll("\\s+", " ");
        return cleaned.length() >= 2 && cleaned.length() <= 80 ? cleaned : null;
    }

    // A counsellor (or the manager) registers a new student. The server makes the registration number
    // and a temporary password, and the student must change that password at their first login.
    private Message handleRegisterStudent(Message m) {
        if (!(m.getPayload() instanceof RegisterStudentRequest)) {
            return new Message(MessageType.ERROR, "Malformed request");
        }
        if (!AccountRules.canManage(currentUser, Role.STUDENT)) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        RegisterStudentRequest req = (RegisterStudentRequest) m.getPayload();

        String name = cleanName(req.getName());
        if (name == null) {
            return new Message(MessageType.ERROR, "Enter the student's full name");
        }
        if (req.getTrack() == null || !Catalog.TRACKS.contains(req.getTrack())) {
            return new Message(MessageType.ERROR, "Choose a valid track");
        }
        if (req.getSemester() == null || !Catalog.SEMESTERS.contains(req.getSemester())) {
            return new Message(MessageType.ERROR, "Choose a valid semester");
        }

        return createAccount(Role.STUDENT, name, req.getTrack(), req.getSemester(),
                MessageType.STUDENT_REGISTERED);
    }

    // The manager hires a staff member. The role decides the permissions, never the client.
    private Message handleHireStaff(Message m) {
        if (!(m.getPayload() instanceof HireStaffRequest)) {
            return new Message(MessageType.ERROR, "Malformed request");
        }

        HireStaffRequest req = (HireStaffRequest) m.getPayload();
        Role role = req.getRole();

        if (role == null || !AccountRules.isHireable(role) || !AccountRules.canManage(currentUser, role)) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        String name = cleanName(req.getName());
        if (name == null) {
            return new Message(MessageType.ERROR, "Enter the staff member's full name");
        }

        return createAccount(role, name, null, null, MessageType.STAFF_HIRED);
    }

    // Shared by registering and hiring. Only the password hash is stored: the temporary password
    // itself exists only in this reply, so it is shown to the admin once and nowhere else.
    private Message createAccount(Role role, String name, String track, Integer semester, MessageType replyType) {
        String regNo = userDAO.nextRegNo(AccountRules.regNoPrefix(role), Year.now().getValue());
        String temporaryPassword = TempPassword.generate();

        Document account = new Document("regNo", regNo)
                .append("name", name)
                .append("passwordHash", BCrypt.hashpw(temporaryPassword, BCrypt.gensalt()))
                .append("role", role.name())
                .append("active", true)
                .append("mustChangePassword", true);

        if (role == Role.STUDENT) {
            account.append("track", track).append("semester", semester);
        } else {
            account.append("permissions", new ArrayList<>(RolePermissions.forRole(role)));
        }
        userDAO.insert(account);

        audit(role == Role.STUDENT ? "STUDENT_REGISTERED" : "STAFF_HIRED", regNo,
                name + " (" + role.getTitle() + ")");
        return new Message(replyType, new TemporaryCredentials(regNo, name, temporaryPassword));
    }

    // The accounts this admin is allowed to manage. A counsellor sees students. The manager sees students
    // and staff. Managers themselves are never listed, because they cannot be changed through the app.
    private Message handleListAccounts() {
        List<String> roles = new ArrayList<>();
        if (AccountRules.canManage(currentUser, Role.STUDENT)) {
            roles.add(Role.STUDENT.name());
        }
        if (AccountRules.canManage(currentUser, Role.INSTRUCTOR)) {
            roles.add(Role.INSTRUCTOR.name());
            roles.add(Role.COUNSELLOR.name());
            roles.add(Role.MAINTENANCE.name());
        }
        if (roles.isEmpty()) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        ArrayList<AccountSummary> list = new ArrayList<>();
        for (Document d : userDAO.findByRoles(roles)) {
            list.add(new AccountSummary(
                    d.getString("regNo"),
                    d.getString("name"),
                    Role.valueOf(d.getString("role")),
                    d.getString("track"),
                    d.getInteger("semester"),
                    d.getBoolean("active", true),
                    d.getBoolean("mustChangePassword", false)));
        }
        return new Message(MessageType.ACCOUNT_LIST, list);
    }

    // Checks that the current user may act on this account. Returns an ERROR reply if not, or null if fine.
    private Message refuseIfNotAllowed(Document target) {
        if (target == null) {
            return new Message(MessageType.ERROR, "Account not found");
        }
        if (target.getString("regNo").equals(currentUser.getRegNo())) {
            return new Message(MessageType.ERROR, "You cannot change your own account here");
        }
        if (!AccountRules.canManage(currentUser, Role.valueOf(target.getString("role")))) {
            return new Message(MessageType.ERROR, "Not allowed");
        }
        return null;
    }

    // An admin gives someone a new temporary password. That also clears any login lock, and it signs the
    // person out everywhere, in case someone else had learned the old password.
    private Message handleResetPassword(Message m) {
        Document target = userDAO.findByRegNo(String.valueOf(m.getPayload()));

        Message refusal = refuseIfNotAllowed(target);
        if (refusal != null) {
            return refusal;
        }

        String regNo = target.getString("regNo");
        String temporaryPassword = TempPassword.generate();

        userDAO.resetPassword(regNo, BCrypt.hashpw(temporaryPassword, BCrypt.gensalt()));
        THROTTLE.recordSuccess(regNo);
        int ended = SessionRegistry.closeSessionsFor(regNo);
        audit("PASSWORD_RESET", regNo, ended + " open session(s) ended");

        return new Message(MessageType.PASSWORD_RESET,
                new TemporaryCredentials(regNo, target.getString("name"), temporaryPassword));
    }

    // Switching an account off signs the person out at once, not at their next login.
    // Accounts are switched off, never deleted, so their records and the audit trail stay intact.
    private Message handleSetAccountActive(Message m) {
        if (!(m.getPayload() instanceof SetActiveRequest)) {
            return new Message(MessageType.ERROR, "Malformed request");
        }

        SetActiveRequest req = (SetActiveRequest) m.getPayload();
        Document target = userDAO.findByRegNo(String.valueOf(req.getRegNo()));

        Message refusal = refuseIfNotAllowed(target);
        if (refusal != null) {
            return refusal;
        }

        String regNo = target.getString("regNo");
        userDAO.setActive(regNo, req.isActive());

        if (req.isActive()) {
            audit("ACCOUNT_REACTIVATED", regNo, "");
        } else {
            int ended = SessionRegistry.closeSessionsFor(regNo);
            audit("ACCOUNT_DEACTIVATED", regNo, ended + " open session(s) ended");
        }
        return new Message(MessageType.ACCOUNT_UPDATED, "Updated");
    }

    // The most recent audit entries, for the manager.
    private Message handleGetAudit() {
        if (!currentUser.hasPermission("VIEW_AUDIT")) {
            return new Message(MessageType.ERROR, "Not allowed");
        }

        ArrayList<AuditEntry> entries = new ArrayList<>();
        for (Document d : auditDAO.findRecent(200)) {
            entries.add(new AuditEntry(
                    d.getLong("time"),
                    d.getString("actor"),
                    d.getString("action"),
                    d.getString("target"),
                    d.getString("detail")));
        }
        return new Message(MessageType.AUDIT_LIST, entries);
    }

    // ---------------------------------------------------------------- login and passwords

    private Message handleLogin(Message m) {
        // A new login attempt ends whatever session this connection had before.
        unregisterSession();
        currentUser = null;

        if (!(m.getPayload() instanceof LoginRequest)) {
            return new Message(MessageType.ERROR, "Malformed login request");
        }

        LoginRequest req = (LoginRequest) m.getPayload();
        String regNo = LoginThrottle.normalize(req.getRegNo());
        long now = System.currentTimeMillis();

        // 1. Locked? The same answer whether or not the reg number exists.
        long lockedFor = THROTTLE.secondsLeft(regNo, now);
        if (lockedFor > 0) {
            return loginFailure(lockMessage(lockedFor));
        }

        // 2. Check the password. A hash is always checked, even for an unknown reg number.
        Document user = userDAO.findByRegNo(regNo);
        String password = req.getPassword();
        String hash = user == null ? DUMMY_HASH : user.getString("passwordHash");
        boolean matches = password != null && hash != null && BCrypt.checkpw(password, hash);

        if (user == null || !matches) {
            boolean justLocked = THROTTLE.recordFailure(regNo, now);
            if (justLocked) {
                audit("LOGIN_LOCKED", regNo, "Too many failed attempts");
                return loginFailure(lockMessage(LoginThrottle.LOCK_MILLIS / 1000));
            }
            // Same message for "no such user" and "wrong password" on purpose.
            return loginFailure("Invalid credentials");
        }

        // 3. The password was right. Only now is it safe to say the account is switched off.
        if (!user.getBoolean("active", true)) {
            THROTTLE.recordSuccess(regNo);
            audit("LOGIN_BLOCKED", regNo, "Account is deactivated");
            return loginFailure("This account has been deactivated. Please contact the branch office.");
        }

        List<String> perms = user.getList("permissions", String.class);
        if (perms == null) perms = new ArrayList<>(); // students have no field

        UserInfo info = new UserInfo(
                user.getString("regNo"),
                user.getString("name"),
                Role.valueOf(user.getString("role")),
                new ArrayList<>(perms),      // plain ArrayList is Serializable
                user.getString("track"),     // null for staff, fine
                user.getInteger("semester"), // null for staff, fine
                user.getBoolean("mustChangePassword", false)
        );

        THROTTLE.recordSuccess(regNo);
        failedLogins = 0;
        currentUser = info;
        registeredAs = info.getRegNo();
        SessionRegistry.register(registeredAs, this);
        audit("LOGIN", info.getRegNo(), "");

        return new Message(MessageType.LOGIN_OK, info);
    }

    // Counts a failed login on this connection, and drops the connection after too many.
    private Message loginFailure(String text) {
        failedLogins++;
        if (failedLogins >= MAX_FAILED_LOGINS_PER_CONNECTION) {
            closeAfterReply = true;
        }
        return new Message(MessageType.LOGIN_FAIL, text);
    }

    private static String lockMessage(long seconds) {
        long minutes = (seconds + 59) / 60;
        return "Too many failed attempts. Try again in " + minutes + (minutes == 1 ? " minute." : " minutes.");
    }

    // Changing your own password. The current password is checked again, so someone who finds a
    // logged-in computer cannot lock the owner out. Wrong guesses count towards the same throttle.
    private Message handleChangePassword(Message m) {
        if (!(m.getPayload() instanceof ChangePasswordRequest)) {
            return new Message(MessageType.ERROR, "Malformed request");
        }

        ChangePasswordRequest req = (ChangePasswordRequest) m.getPayload();
        String regNo = currentUser.getRegNo();
        long now = System.currentTimeMillis();

        long lockedFor = THROTTLE.secondsLeft(regNo, now);
        if (lockedFor > 0) {
            return new Message(MessageType.ERROR, lockMessage(lockedFor));
        }

        Document user = userDAO.findByRegNo(regNo);
        if (user == null) {
            return new Message(MessageType.ERROR, "Account not found");
        }

        String oldPassword = req.getOldPassword();
        if (oldPassword == null || !BCrypt.checkpw(oldPassword, user.getString("passwordHash"))) {
            if (THROTTLE.recordFailure(regNo, now)) {
                audit("LOGIN_LOCKED", regNo, "Too many wrong current passwords");
            }
            return new Message(MessageType.ERROR, "The current password is incorrect");
        }

        String problem = PasswordPolicy.check(req.getNewPassword(), regNo, oldPassword);
        if (problem != null) {
            return new Message(MessageType.ERROR, problem);
        }

        userDAO.updatePassword(regNo, BCrypt.hashpw(req.getNewPassword(), BCrypt.gensalt()));
        THROTTLE.recordSuccess(regNo);
        audit("PASSWORD_CHANGED", regNo, "");

        // From now on this connection is a normal one. The updated user goes back to the client.
        currentUser = currentUser.withMustChangePassword(false);
        return new Message(MessageType.PASSWORD_CHANGED, currentUser);
    }

    // Writes one line to the audit log, naming whoever is logged in on this connection.
    private void audit(String action, String target, String detail) {
        String actor = currentUser != null ? currentUser.getRegNo() : "(not logged in)";
        auditDAO.log(actor, action, target, detail);
    }
}