package com.Unicheck.attendance.tracker.auth;

import com.google.gson.annotations.SerializedName;

/**
 * Matches the JSON actually returned by Supabase Auth (GoTrue) from
 * /auth/v1/signup, /auth/v1/token?grant_type=password, and
 * /auth/v1/token?grant_type=refresh_token — all three return this same
 * shape on success.
 *
 * IMPORTANT: if "Confirm email" is enabled in the Supabase dashboard
 * (Authentication → Providers → Email), a fresh signup returns HTTP 200
 * with a "user" object but accessToken/refreshToken will be null/absent —
 * the account exists but has no active session until the user clicks the
 * confirmation link in their email. Callers MUST check
 * hasActiveSession() rather than assuming a session exists just because
 * the HTTP call succeeded.
 */
public class GoTrueSession {
    @SerializedName("access_token")  private String accessToken;
    @SerializedName("refresh_token") private String refreshToken;
    @SerializedName("expires_in")    private long   expiresInSeconds; // e.g. 3600
    @SerializedName("token_type")    private String tokenType;       // "bearer"
    @SerializedName("user")         private GoTrueUser user;

    public String getAccessToken()     { return accessToken; }
    public String getRefreshToken()    { return refreshToken; }
    public long getExpiresInSeconds()  { return expiresInSeconds; }
    public GoTrueUser getUser()        { return user; }

    /** True only if this response actually carries a usable session. */
    public boolean hasActiveSession() {
        return accessToken != null && !accessToken.isEmpty()
            && refreshToken != null && !refreshToken.isEmpty();
    }

    public static class GoTrueUser {
        @SerializedName("id")                 private String id;    // this becomes auth.uid() server-side
        @SerializedName("email")              private String email;
        @SerializedName("confirmed_at")       private String confirmedAt; // null until email confirmed
        @SerializedName("user_metadata")      private UserMetadata userMetadata;

        public String getId()            { return id; }
        public String getEmail()         { return email; }
        public boolean isEmailConfirmed(){ return confirmedAt != null; }
        public String getFullName() {
            return userMetadata != null && userMetadata.fullName != null
                ? userMetadata.fullName : "Teacher";
        }
        // NOTE: this reads the role echoed back in the signup/login response's
        // user_metadata, which is convenient right after signup but is
        // client-supplied at account-creation time and never updated after.
        // It is NOT the source of truth for "what can this account do" —
        // that's public.profiles.role in the database, read via
        // SupabaseApi.getMyProfile() (see RoleRouter). This getter exists
        // only as a same-request-cycle convenience for RegisterActivity to
        // route immediately after signup without an extra network round trip.
        public String getRole() {
            return userMetadata != null && userMetadata.role != null
                ? userMetadata.role : "teacher";
        }
        public String getStudentId() {
            return userMetadata != null ? userMetadata.studentIdNumber : null;
        }
    }

    public static class UserMetadata {
        @SerializedName("full_name")         private String fullName;
        @SerializedName("role")              private String role;
        @SerializedName("student_id_number") private String studentIdNumber;
        @SerializedName("guardian_name")     private String guardianName;
    }
}
