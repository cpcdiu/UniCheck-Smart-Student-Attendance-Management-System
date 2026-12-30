package com.Unicheck.attendance.tracker.network;

import com.google.gson.annotations.SerializedName;

public class ProfileResponse {
    @SerializedName("id")                 private String id; // matches auth.uid(), same as Supabase user id
    @SerializedName("full_name")          private String fullName;
    @SerializedName("role")               private String role;             // "teacher" | "student" | "admin"
    @SerializedName("student_id_number")  private String studentIdNumber;  // null for teacher/admin
    @SerializedName("guardian_name")      private String guardianName;     // null for teacher/admin
    @SerializedName("email")              private String email;

    public String getId()              { return id; }
    public String getFullName()        { return fullName; }
    // Defaults to "teacher" for safety: a profile row from before the roles
    // migration (supabase/003_roles_and_academic_system.sql) was backfilled
    // to 'teacher' in the database already, so this default is purely a
    // client-side belt-and-suspenders in case that column is ever missing
    // from a response for some reason — it should never actually be null.
    //
    // Also trims/lowercases: normally the DB-side trigger added in
    // 005_repair_and_harden_roles.sql guarantees a clean value, but this
    // is a second, independent line of defense on the client so that a
    // stray "Admin" or "admin " (e.g. from a hand-run SQL UPDATE against
    // an older, unhardened project) still compares equal to "admin" here
    // instead of silently falling through to the teacher dashboard.
    public String getRole() {
        if (role == null) return "teacher";
        String normalized = role.trim().toLowerCase(java.util.Locale.ROOT);
        return normalized.isEmpty() ? "teacher" : normalized;
    }
    public String getStudentIdNumber() { return studentIdNumber; }
    public String getGuardianName()    { return guardianName; }
    public String getEmail()           { return email; }
}
