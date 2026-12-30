package com.Unicheck.attendance.tracker.auth;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import retrofit2.Response;

/**
 * GoTrue's error responses aren't perfectly consistent across every
 * endpoint/version — different failures show up as "error_description",
 * "msg", or "error". This pulls out whichever field is present and falls
 * back to a generic message keyed off the HTTP status if the body doesn't
 * parse as JSON at all (e.g. a plain-text gateway error).
 */
public final class AuthErrorParser {
    private AuthErrorParser() {}

    private static class GoTrueError {
        @SerializedName("error_description") String errorDescription;
        @SerializedName("msg")               String msg;
        @SerializedName("error")             String error;
        @SerializedName("code")              Object code;
    }

    public static String parse(Response<?> response) {
        int status = response.code();
        String bodyString = null;
        try {
            if (response.errorBody() != null) {
                bodyString = response.errorBody().string();
            }
        } catch (Exception ignored) { /* fall through to generic message */ }

        if (bodyString != null && !bodyString.isEmpty()) {
            try {
                GoTrueError err = new Gson().fromJson(bodyString, GoTrueError.class);
                if (err != null) {
                    if (err.errorDescription != null) return humanize(err.errorDescription, status);
                    if (err.msg != null)               return humanize(err.msg, status);
                    if (err.error != null)              return humanize(err.error, status);
                }
            } catch (Exception ignored) { /* body wasn't valid JSON — fall through */ }
        }
        return genericMessageFor(status);
    }

    /** Rewrites a couple of common raw GoTrue messages into friendlier app copy. */
    private static String humanize(String raw, int status) {
        String lower = raw.toLowerCase();
        if (lower.contains("user already registered") || lower.contains("already registered")) {
            return "An account with this email already exists. Try signing in instead.";
        }
        if (lower.contains("invalid login credentials")) {
            return "Incorrect email or password.";
        }
        if (lower.contains("email not confirmed")) {
            return "Please confirm your email before signing in. Check your inbox (Project: " + com.Unicheck.attendance.tracker.network.ApiClient.SUPABASE_URL + ")";
        }
        if (lower.contains("password") && lower.contains("weak")) {
            return "That password is too weak. Try a longer one with a mix of letters and numbers.";
        }
        if (lower.contains("duplicate_student_id_number")) {
            // Raised by the handle_new_user() trigger, see
            // supabase/003_roles_and_academic_system.sql — a duplicate
            // student_id_number fails the whole signup transaction with a
            // raw Postgres exception wrapped in a generic GoTrue error;
            // this turns it into something a student can actually act on.
            return "This Student ID is already registered to another account.";
        }
        if (lower.contains("rate limit")) {
            return "Too many attempts. Please wait a minute and try again.";
        }
        return raw; // already human-readable enough
    }

    private static String genericMessageFor(int status) {
        switch (status) {
            case 400: return "That request wasn't valid. Please check your details and try again.";
            case 401: return "Incorrect email or password.";
            case 403: return "That action isn't allowed.";
            case 422: return "Please check your email and password and try again.";
            case 429: return "Too many attempts. Please wait a minute and try again.";
            default:  return "Something went wrong (code " + status + "). Please try again.";
        }
    }
}
