package com.Unicheck.attendance.tracker.auth;

import com.google.gson.annotations.SerializedName;

/** Body for POST /auth/v1/token?grant_type=refresh_token */
public class RefreshGrantRequest {
    @SerializedName("refresh_token") private final String refreshToken;

    public RefreshGrantRequest(String refreshToken) {
        this.refreshToken = refreshToken;
    }
}
