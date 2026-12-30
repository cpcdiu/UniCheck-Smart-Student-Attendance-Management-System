package com.Unicheck.attendance.tracker.auth;

import com.google.gson.annotations.SerializedName;
import java.util.HashMap;
import java.util.Map;

/**
 * Body for POST /auth/v1/signup.
 * "data" is Supabase Auth's user-metadata bag — anything in here is copied
 * into new.raw_user_meta_data, which the handle_new_user() trigger reads to
 * populate public.profiles.full_name. This is the ONLY path that ever sets
 * a display name; the app never inserts into profiles directly.
 */
public class SignUpRequest {
    @SerializedName("email")    private final String email;
    @SerializedName("password") private final String password;
    @SerializedName("data")     private final Map<String, String> data;

    /** Teacher/admin signup — no student-only fields. */
    public SignUpRequest(String email, String password, String fullName, String role) {
        this.email = email;
        this.password = password;
        this.data = new HashMap<>();
        this.data.put("full_name", fullName);
        this.data.put("role", role);
    }

    /**
     * Student signup — includes studentIdNumber (matched against teacher
     * roster entries in public.students to auto-resolve enrollments, see
     * supabase/003_roles_and_academic_system.sql "enrollments" view) and
     * guardianName. Both flow through Supabase's raw_user_meta_data into
     * the handle_new_user() trigger, same path as full_name always has —
     * the app never inserts into profiles directly.
     */
    public SignUpRequest(String email, String password, String fullName, String role,
                          String studentIdNumber, String guardianName) {
        this.email = email;
        this.password = password;
        this.data = new HashMap<>();
        this.data.put("full_name", fullName);
        this.data.put("role", role);
        this.data.put("student_id_number", studentIdNumber);
        this.data.put("guardian_name", guardianName);
    }
}
