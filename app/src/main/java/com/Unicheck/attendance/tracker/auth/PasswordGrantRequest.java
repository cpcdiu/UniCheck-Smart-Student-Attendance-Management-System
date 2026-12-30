package com.Unicheck.attendance.tracker.auth;

import com.google.gson.annotations.SerializedName;

/** Body for POST /auth/v1/token?grant_type=password */
public class PasswordGrantRequest {
    @SerializedName("email")    private final String email;
    @SerializedName("password") private final String password;

    public PasswordGrantRequest(String email, String password) {
        this.email = email;
        this.password = password;
    }
}
