package com.uniapp.server.security;

import java.nio.charset.StandardCharsets;

// The rules for a new password. The client shows some of them as a convenience,
// but this is the check that counts.
public class PasswordPolicy {

    public static final int MIN_LENGTH = 8;

    // BCrypt only reads the first 72 bytes of a password, so a longer one would be silently cut short.
    public static final int MAX_BYTES = 72;

    // Returns a description of the problem, or null if the password is acceptable.
    public static String check(String newPassword, String regNo, String oldPassword) {
        if (newPassword == null || newPassword.length() < MIN_LENGTH) {
            return "The new password must be at least " + MIN_LENGTH + " characters";
        }
        if (newPassword.trim().isEmpty()) {
            return "The new password cannot be only spaces";
        }
        if (newPassword.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            return "The new password is too long";
        }
        if (regNo != null && newPassword.equalsIgnoreCase(regNo.trim())) {
            return "The new password cannot be your registration number";
        }
        if (newPassword.equals(oldPassword)) {
            return "Choose a password different from the current one";
        }
        return null;
    }
}