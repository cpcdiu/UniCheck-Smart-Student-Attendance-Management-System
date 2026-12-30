package com.Unicheck.attendance.tracker.auth;

import com.google.gson.annotations.SerializedName;

/**
 * Body for PUT /auth/v1/user — sets a new password for the user identified
 * by whichever access token is attached to the request (the short-lived
 * recovery access token obtained from the reset-password deep link, in the
 * password-reset flow specifically).
 */
public class UpdatePasswordRequest {
    @SerializedName("password") private final String password;

    public UpdatePasswordRequest(String password) {
        this.password = password;
    }
}
