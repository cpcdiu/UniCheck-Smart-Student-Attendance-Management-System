// ===============================
// FILE: PostgrestErrorParser.java
// PURPOSE: Turns a raw PostgREST error body (the kind Supabase's data API
//          returns on a failed insert/select/update) into a message a
//          teacher — not a backend developer — can actually act on.
//
// WHY THIS EXISTS: PostgREST error bodies are accurate but not remotely
// user-facing, e.g.:
//   {"code":"PGRST204","details":null,"hint":null,
//    "message":"Could not find the 'owner_id' column of 'classes' in the
//    schema cache"}
// That specific shape means one thing in this app: the Supabase project's
// database is still on an OLDER version of the schema than what
// supabase/001_schema.sql defines — i.e. that migration was never run (or
// only partially run) against this project. That is a one-time setup gap,
// not something the user did wrong and not something the app can silently
// route around (there is no legitimate fallback for "the column your data
// depends on doesn't exist yet"). So rather than surface the raw JSON, this
// detects that specific situation and tells whoever's staring at the error
// exactly what to do about it.
//
// Every other PostgREST error code falls back to a still-friendlier-than-
// raw-JSON generic message, keyed off the HTTP status, with the raw body
// appended in parentheses for anyone who wants to debug further (a
// developer, or the same message pasted into a support request).
// ===============================
package com.Unicheck.attendance.tracker.network;

import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;

import retrofit2.Response;

public final class PostgrestErrorParser {
    private PostgrestErrorParser() {}

    private static class PostgrestError {
        @SerializedName("code")    String code;
        @SerializedName("message") String message;
        @SerializedName("details") String details;
        @SerializedName("hint")    String hint;
    }

    /**
     * @param what a short label for what was being attempted, e.g. "back up classes" —
     *             used only to phrase the friendly message naturally.
     */
    public static String parse(Response<?> response, String what) {
        int status = response.code();
        String bodyString = readBody(response);
        PostgrestError err = tryParseJson(bodyString);

        if (err != null && err.code != null) {
            String schemaGapMessage = messageForSchemaGap(err, what);
            if (schemaGapMessage != null) return schemaGapMessage;
            String conflictMessage = messageForScheduleConflict(err, what);
            if (conflictMessage != null) return conflictMessage;
            String roleStateMessage = messageForRoleStateError(err, status, what);
            if (roleStateMessage != null) return roleStateMessage;
        }

        String detail = (err != null && err.message != null) ? err.message
                : (bodyString != null && !bodyString.isEmpty()) ? bodyString
                : null;

        String generic = "Couldn't " + what + " (server error " + status + ").";
        return detail != null ? generic + " Details: " + detail : generic;
    }

    /**
     * Recognizes the specific PostgREST codes that mean "the database
     * schema doesn't match what the app expects" — almost always because
     * supabase/001_schema.sql hasn't been run (or fully run) against this
     * Supabase project yet. Returns null for anything else, so the caller
     * falls through to the generic message.
     */
    private static String messageForSchemaGap(PostgrestError err, String what) {
        String code = err.code;
        String msg = err.message != null ? err.message.toLowerCase() : "";

        boolean missingColumnOrTable =
                "PGRST204".equals(code)   // column not found in schema cache
             || "PGRST205".equals(code)   // table/view not found in schema cache
             || "42P01".equals(code)      // undefined_table (raw Postgres code)
             || "42703".equals(code)      // undefined_column (raw Postgres code)
             || msg.contains("could not find")
             || msg.contains("schema cache");

        if (!missingColumnOrTable) return null;

        return "Couldn't " + what + " — the database is missing a table or column this app needs "
             + "(" + (err.message != null ? err.message : code) + "). "
             + "This means the Supabase project's schema is out of date: open the Supabase dashboard, "
             + "go to SQL Editor, and run the latest supabase/001_schema.sql migration from the project, "
             + "then try again.";
    }

    /**
     * Recognizes Postgres's exclusion-constraint violation code (23P01) —
     * the mechanism behind routines_no_teacher_overlap,
     * routines_no_room_overlap, and exams_no_room_overlap (see
     * supabase/003_roles_and_academic_system.sql). Unlike the schema-gap
     * case above, this is NOT a setup problem — it means the database
     * correctly rejected a genuine double-booking. Returns a message that
     * says so plainly rather than surfacing raw constraint-name text.
     */
    private static String messageForScheduleConflict(PostgrestError err, String what) {
        if (!"23P01".equals(err.code)) return null;
        String msg = err.message != null ? err.message : "";
        // Postgres's exclusion-violation message embeds the literal
        // constraint name verbatim, e.g.:
        //   conflicting key value violates exclusion constraint "routines_no_room_overlap"
        // Matching the exact constraint names (not a loose "room" substring)
        // avoids ever misclassifying which conflict actually fired.
        if (msg.contains("routines_no_room_overlap") || msg.contains("exams_no_room_overlap")) {
            return "⚠️ Room Conflict: This classroom is already scheduled during this time.";
        }
        if (msg.contains("routines_no_teacher_overlap")) {
            return "⚠️ Schedule Conflict: This teacher already has a class during this time.";
        }
        return "⚠️ Schedule Conflict: This time slot conflicts with an existing entry.";
    }

    /**
     * Recognizes a server error (typically 500) coming from evaluating one
     * of the role-dependent RLS policies (classes_select_admin,
     * students_select_admin, attendance_select_admin, etc. — see
     * supabase/003_roles_and_academic_system.sql) — the most common real
     * cause is a profiles.role value that doesn't satisfy those policies'
     * exact-text comparisons, most often because it was set with a raw
     * SQL UPDATE (extra whitespace/case, or a mistyped WHERE clause) 
     * instead of the admin_set_staff_role() RPC that Teacher Management
     * uses, which always writes a clean, validated value.
     */
    private static String messageForRoleStateError(PostgrestError err, int status, String what) {
        String code = err.code != null ? err.code : "";
        String msg = err.message != null ? err.message.toLowerCase() : "";

        boolean looksLikePolicyEvalFailure =
                status >= 500
             || "42501".equals(code)     // insufficient_privilege
             || msg.contains("permission denied")
             || msg.contains("row-level security")
             || msg.contains("policy");

        if (!looksLikePolicyEvalFailure) return null;

        return "Couldn't " + what + " (server error " + status + "). "
             + "This usually means this account's role isn't in a state the database "
             + "recognizes yet. If a role was just changed for this account outside the "
             + "app (e.g. directly in the Supabase SQL editor instead of Teacher "
             + "Management), run supabase/005_repair_and_harden_roles.sql and then sign "
             + "out and back in. If nothing was changed, try again in a moment.";
    }

    private static String readBody(Response<?> response) {
        try {
            if (response.errorBody() != null) {
                return response.errorBody().string();
            }
        } catch (Exception ignored) {
            // Body already consumed or unreadable — fall through to null.
        }
        return null;
    }

    private static PostgrestError tryParseJson(String bodyString) {
        if (bodyString == null || bodyString.isEmpty()) return null;
        try {
            return new Gson().fromJson(bodyString, PostgrestError.class);
        } catch (Exception ignored) {
            return null;
        }
    }
}
