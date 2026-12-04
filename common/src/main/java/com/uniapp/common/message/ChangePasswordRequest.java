package com.uniapp.common.message;

import java.io.Serializable;

// The user's current password and the one they want instead.
// There is deliberately no toString(), so a password can never end up in a log by accident.
public class ChangePasswordRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String oldPassword;
    private final String newPassword;

    public ChangePasswordRequest(String oldPassword, String newPassword) {
        this.oldPassword = oldPassword;
        this.newPassword = newPassword;
    }

    public String getOldPassword() {
        return oldPassword;
    }

    public String getNewPassword() {
        return newPassword;
    }
}