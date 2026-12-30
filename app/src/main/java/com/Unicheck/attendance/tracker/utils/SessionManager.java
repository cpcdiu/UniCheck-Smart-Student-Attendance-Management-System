// ===============================
// FILE: SessionManager.java
// PURPOSE: Stores the Supabase Auth session (access token, refresh token,
//          user id, display name) encrypted at rest on-device, and answers
//          "is the current session actually still valid" based on real
//          token expiry — not just a boolean flag.
//
// SECURITY NOTE: this class NEVER stores a password, in any form, anywhere.
// That is the entire point of moving to Supabase Auth: passwords exist only
// as an in-memory value during the login/register network call itself, and
// are never written to disk, this class, SQLite, or any log. What's stored
// here is a short-lived access token (expires in ~1 hour) and a refresh
// token (used to silently obtain a new access token without asking the
// teacher to log in again). Both are revocable server-side and neither one
// is the teacher's actual password.
// ===============================
package com.Unicheck.attendance.tracker.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKey;

import com.Unicheck.attendance.tracker.auth.GoTrueSession;

import java.io.IOException;
import java.security.GeneralSecurityException;

public class SessionManager {
    private static final String TAG = "SessionManager";
    private static final String PREFS_NAME = "unicheck_session_secure";

    private static final String K_ACCESS_TOKEN  = "access_token";
    private static final String K_REFRESH_TOKEN = "refresh_token";
    private static final String K_EXPIRES_AT_MS = "expires_at_ms";
    private static final String K_USER_ID       = "user_id";
    private static final String K_FULL_NAME     = "full_name";
    private static final String K_ROLE          = "role";
    private static final String K_STUDENT_ID    = "student_id_number";

    // Refresh a little before the token actually expires, so an in-flight
    // request never gets caught by a token that dies mid-call.
    private static final long EXPIRY_SAFETY_MARGIN_MS = 60_000L; // 60 seconds

    private final SharedPreferences prefs;

    public SessionManager(Context context) {
        SharedPreferences p;
        try {
            MasterKey masterKey = new MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build();
            p = EncryptedSharedPreferences.create(
                    context,
                    PREFS_NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (GeneralSecurityException | IOException e) {
            // Extremely unlikely on a real device (would mean the Android
            // keystore itself is unavailable), but if it ever happens we
            // must not crash the app on every single launch. Falling back to
            // plain SharedPreferences is still far better than crash-looping,
            // and tokens (unlike passwords) are short-lived and revocable.
            Log.e(TAG, "EncryptedSharedPreferences unavailable, falling back to plain prefs", e);
            p = context.getSharedPreferences(PREFS_NAME + "_fallback", Context.MODE_PRIVATE);
        }
        this.prefs = p;
    }

    /** Persists a freshly-issued session immediately after signup/login/refresh. */
    public void saveSession(GoTrueSession session) {
        if (session == null || !session.hasActiveSession()) return;
        long expiresAtMs = System.currentTimeMillis() + (session.getExpiresInSeconds() * 1000L);
        SharedPreferences.Editor e = prefs.edit();
        e.putString(K_ACCESS_TOKEN, session.getAccessToken());
        e.putString(K_REFRESH_TOKEN, session.getRefreshToken());
        e.putLong(K_EXPIRES_AT_MS, expiresAtMs);
        if (session.getUser() != null) {
            e.putString(K_USER_ID, session.getUser().getId());
            e.putString(K_FULL_NAME, session.getUser().getFullName());
            e.putString(K_ROLE, session.getUser().getRole());
            e.putString(K_STUDENT_ID, session.getUser().getStudentId());
        }
        e.apply();
    }

    /** Updates just the token pair + expiry after a silent refresh — user id/name are unchanged. */
    public void updateTokens(GoTrueSession refreshed) {
        if (refreshed == null || !refreshed.hasActiveSession()) return;
        long expiresAtMs = System.currentTimeMillis() + (refreshed.getExpiresInSeconds() * 1000L);
        prefs.edit()
            .putString(K_ACCESS_TOKEN, refreshed.getAccessToken())
            .putString(K_REFRESH_TOKEN, refreshed.getRefreshToken())
            .putLong(K_EXPIRES_AT_MS, expiresAtMs)
            .apply();
    }

    /** The durable per-teacher key used for every local DB query and every RLS-scoped cloud request. */
    public String getUserId()      { return prefs.getString(K_USER_ID, ""); }
    public String getFullName()    { return prefs.getString(K_FULL_NAME, "Teacher"); }
    public String getRole()        { return prefs.getString(K_ROLE, "teacher"); }
    public String getStudentId()   { return prefs.getString(K_STUDENT_ID, ""); }
    public String getAccessToken() { return prefs.getString(K_ACCESS_TOKEN, ""); }
    public String getRefreshToken(){ return prefs.getString(K_REFRESH_TOKEN, ""); }

    /** Persists profile-specific fields fetched from the public.profiles table. */
    public void updateProfile(String fullName, String role, String studentId) {
        prefs.edit()
                .putString(K_FULL_NAME, fullName)
                .putString(K_ROLE, role)
                .putString(K_STUDENT_ID, studentId)
                .apply();
    }

    /** True if we have a token AND it hasn't passed its expiry (with safety margin). */
    public boolean hasUnexpiredAccessToken() {
        String token = getAccessToken();
        long expiresAt = prefs.getLong(K_EXPIRES_AT_MS, 0L);
        return !token.isEmpty() && System.currentTimeMillis() < (expiresAt - EXPIRY_SAFETY_MARGIN_MS);
    }

    /**
     * True if there's at least a refresh token on file, even if the access
     * token itself has expired — meaning a silent refresh should be
     * attempted before deciding the user is actually logged out.
     */
    public boolean hasRefreshToken() {
        return !getRefreshToken().isEmpty();
    }

    /** True if we have enough to consider the teacher "logged in" at all (access OR refreshable). */
    public boolean isLoggedIn() {
        return hasUnexpiredAccessToken() || hasRefreshToken();
    }

    /** Clears everything — access token, refresh token, user id, name. Nothing is left behind. */
    public void logout() {
        prefs.edit().clear().apply();
    }
}
