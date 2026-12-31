package com.uniapp.server.security;

import com.uniapp.common.model.Role;
import com.uniapp.common.model.UserInfo;

// WHO MAY ACT ON WHOM. Every account action (register, hire, reset a password, switch on or off) asks
// this one class, so the rules live in one place and can be tested on their own.
//
//   REGISTER_STUDENTS  -> actions on student accounts
//   MANAGE_STAFF       -> actions on instructor, counsellor and maintenance accounts
//   managers           -> nobody. Manager accounts can only be changed directly in the database.
//
// Because a counsellor can only touch students and a manager can only touch non-managers, nobody can
// act on their own account through the app.
public class AccountRules {

    public static boolean canManage(UserInfo actor, Role target) {
        switch (target) {
            case STUDENT:
                return actor.hasPermission("REGISTER_STUDENTS");
            case INSTRUCTOR:
            case COUNSELLOR:
            case MAINTENANCE:
                return actor.hasPermission("MANAGE_STAFF");
            default:
                return false; // MANAGER
        }
    }

    // The staff roles that can be hired through the app. Managers cannot, which stops a manager
    // from creating more managers.
    public static boolean isHireable(Role role) {
        return role == Role.INSTRUCTOR || role == Role.COUNSELLOR || role == Role.MAINTENANCE;
    }

    // The first part of a generated registration number, for example STU in STU/2026/0001.
    public static String regNoPrefix(Role role) {
        switch (role) {
            case STUDENT:
                return "STU";
            case INSTRUCTOR:
                return "INS";
            case COUNSELLOR:
                return "CNS";
            case MAINTENANCE:
                return "MNT";
            default:
                return "MGR";
        }
    }
}