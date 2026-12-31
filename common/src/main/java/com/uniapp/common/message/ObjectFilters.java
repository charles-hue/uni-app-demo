package com.uniapp.common.message;

import java.io.ObjectInputFilter;

// THE DESERIALIZATION ALLOW-LIST.
//
// Java turns bytes into objects when it reads from an ObjectInputStream, and a hostile sender can use that
// to make a program build objects it never meant to. The defence is a filter that lists, by name, the only
// classes the stream may build. Anything else is refused before it is created, and the read fails.
//
// Each side gets its own list, holding only the classes it actually receives. The server never receives a
// UserInfo, and the client never receives a LoginRequest.
//
// The limits stop a sender from using oversized or deeply nested data to exhaust memory. They differ by side.
// Requests are small, so the server's limits are tight. Replies can be whole lists (every announcement,
// every account), so the client's limits are much roomier.
// The java.lang entries are the building blocks of ordinary fields (numbers) and of enums.
public class ObjectFilters {

    private static final String SERVER_LIMITS = "maxdepth=10;maxrefs=1000;maxbytes=65536;maxarray=1000";
    private static final String CLIENT_LIMITS = "maxdepth=10;maxrefs=500000;maxbytes=16000000;maxarray=100000";

    private static final String BUILDING_BLOCKS =
            "java.lang.Enum;java.lang.Number;java.lang.Integer;java.lang.Long";

    // What clients may send to the server.
    private static final String FROM_CLIENTS =
            "com.uniapp.common.message.Message;"
                    + "com.uniapp.common.message.MessageType;"
                    + "com.uniapp.common.message.LoginRequest;"
                    + "com.uniapp.common.message.ChangePasswordRequest;"
                    + "com.uniapp.common.message.OpenRequest;"
                    + "com.uniapp.common.message.RegisterStudentRequest;"
                    + "com.uniapp.common.message.HireStaffRequest;"
                    + "com.uniapp.common.message.SetActiveRequest;"
                    + "com.uniapp.common.model.Announcement;"
                    + "com.uniapp.common.model.Role;";

    // What the server may send to a client.
    private static final String FROM_SERVER =
            "com.uniapp.common.message.Message;"
                    + "com.uniapp.common.message.MessageType;"
                    + "com.uniapp.common.model.UserInfo;"
                    + "com.uniapp.common.model.Role;"
                    + "com.uniapp.common.model.Announcement;"
                    + "com.uniapp.common.model.CourseInfo;"
                    + "com.uniapp.common.model.AttendanceRecord;"
                    + "com.uniapp.common.model.AttendanceRecord$Status;"
                    + "com.uniapp.common.model.TemporaryCredentials;"
                    + "com.uniapp.common.model.AccountSummary;"
                    + "com.uniapp.common.model.AuditEntry;"
                    + "java.util.ArrayList;"
                    // Reading a non-empty ArrayList makes Java check the array behind it, and for arrays
                    // the filter looks at the element type. Plain Object is needed for that check. It does
                    // not let anything in: every element is still checked against this list one by one.
                    + "java.lang.Object;";

    // The final '!*' means: refuse every class not named above.
    public static ObjectInputFilter forServer() {
        return ObjectInputFilter.Config.createFilter(FROM_CLIENTS + BUILDING_BLOCKS + ";" + SERVER_LIMITS + ";!*");
    }

    public static ObjectInputFilter forClient() {
        return ObjectInputFilter.Config.createFilter(FROM_SERVER + BUILDING_BLOCKS + ";" + CLIENT_LIMITS + ";!*");
    }
}