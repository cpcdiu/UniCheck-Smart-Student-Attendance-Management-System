package com.Unicheck.attendance.tracker.auth;

import com.google.gson.annotations.SerializedName;

/** Body for POST /auth/v1/recover — requests a password-reset email. */
public class RecoverRequest {
    @SerializedName("email") private final String email;

    public RecoverRequest(String email) {
        this.email = email;
    }
}
