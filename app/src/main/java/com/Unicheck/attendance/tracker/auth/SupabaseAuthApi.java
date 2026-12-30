// ===============================
// FILE: SupabaseAuthApi.java
// PURPOSE: Talks to Supabase's built-in Auth service (GoTrue) directly over
//          REST — the same free tier every Supabase project already has.
//          No Firebase, no paid auth provider: this is Supabase Auth itself.
//
// Every one of these endpoints is called with ONLY the anon apikey header
// (never a user's access token, since by definition the user isn't
// authenticated yet during signup/login). That is correct and expected —
// these endpoints exist specifically to be called by anonymous clients to
// *become* authenticated.
// ===============================
package com.Unicheck.attendance.tracker.auth;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.Header;
import retrofit2.http.Headers;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Query;

public interface SupabaseAuthApi {

    /**
     * Creates a new Supabase Auth user. full_name is passed as user metadata
     * and is copied into public.profiles automatically by the
     * handle_new_user() trigger (see supabase/001_schema.sql) — the app
     * never inserts into profiles directly.
     */
    @POST("auth/v1/signup")
    @Headers({"Content-Type: application/json"})
    Call<GoTrueSession> signUp(
        @Body SignUpRequest body,
        @Query("redirect_to") String redirectTo
    );

    /** Email + password login. Returns a fresh access + refresh token pair. */
    @POST("auth/v1/token")
    @Headers({"Content-Type: application/json"})
    Call<GoTrueSession> signIn(
        @Query("grant_type") String grantType, // "password"
        @Body PasswordGrantRequest body
    );

    /**
     * Exchanges a still-valid refresh token for a new access token, without
     * asking the user to log in again. Called on app start whenever the
     * cached access token has expired but the refresh token hasn't.
     */
    @POST("auth/v1/token")
    @Headers({"Content-Type: application/json"})
    Call<GoTrueSession> refreshSession(
        @Query("grant_type") String grantType, // "refresh_token"
        @Body RefreshGrantRequest body
    );

    /**
     * Server-side session invalidation on logout. Best-effort: if this
     * fails (e.g. no internet), the app still clears its local session,
     * but the refresh token may remain valid server-side until it expires
     * naturally. That's an acceptable tradeoff for a free-tier app with no
     * background job runner to retry revocation later.
     */
    @POST("auth/v1/logout")
    Call<Void> signOut(
        @Header("Authorization") String bearerAccessToken
    );

    /**
     * Requests a password-reset email for the given address. GoTrue always
     * returns HTTP 200 for this endpoint whether or not the email actually
     * belongs to a registered account — this is intentional anti-enumeration
     * behavior on Supabase's side (see AuthErrorParser / ForgotPasswordActivity
     * for how the app surfaces one identical message either way).
     *
     * redirectTo tells GoTrue what link to embed in the reset email; it must
     * exactly match an allowed "Redirect URL" configured in the Supabase
     * dashboard (Authentication -&gt; URL Configuration) or GoTrue silently
     * substitutes its own default site URL instead.
     */
    @POST("auth/v1/recover")
    @Headers({"Content-Type: application/json"})
    Call<Void> recoverPassword(
        @Body RecoverRequest body,
        @Query("redirect_to") String redirectTo
    );

    /**
     * Sets a new password for the user identified by the bearer token. In
     * the password-reset flow, that token is the short-lived recovery
     * access token GoTrue issued from the reset-link's fragment -- NOT a
     * normal login session -- so this calls with that recovery token instead
     * of whatever (if anything) is in SessionManager.
     */
    @PUT("auth/v1/user")
    @Headers({"Content-Type: application/json"})
    Call<GoTrueSession> updatePassword(
        @Header("Authorization") String bearerRecoveryAccessToken,
        @Body UpdatePasswordRequest body
    );
}
