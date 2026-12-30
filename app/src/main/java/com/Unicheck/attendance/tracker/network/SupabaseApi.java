// ===============================
// FILE: SupabaseApi.java
// PURPOSE: PostgREST data endpoints for classes/students/attendance/profiles.
//
// NOTE ON HEADERS: unlike the old version of this file, no method here
// takes an apikey/Authorization parameter. Both headers are now attached
// automatically by ApiClient's interceptor (see ApiClient.getDataClient),
// using whatever the CURRENTLY logged-in user's access token is at call
// time. This is not just tidier — it's what makes it structurally
// impossible for a call site to accidentally send the wrong user's token
// or forget the header entirely.
//
// NOTE ON OWNERSHIP FILTERS: the old version filtered every GET by
// ?owner_username=eq.X, trusting the client to ask only for its own data.
// That filter is GONE here — not because it's unnecessary, but because
// Postgres Row Level Security (see supabase/001_schema.sql) now enforces
// it server-side unconditionally. A GET to /rest/v1/classes with a valid
// user token returns ONLY that user's classes, full stop, regardless of
// what query parameters are or aren't present. Removing the client-side
// filter doesn't weaken security — the client-side filter was never real
// security to begin with, just a convenience that happened to also be the
// entire (broken) security model.
// ===============================
package com.Unicheck.attendance.tracker.network;

import java.util.List;
import retrofit2.Call;
import retrofit2.http.*;

public interface SupabaseApi {

    // ── Classes — upload (backup) ───────────────────────────────────────
    // on_conflict=id lets re-uploading an already-synced class update it in
    // place instead of erroring, same idempotent behavior as before.
    @POST("rest/v1/classes?on_conflict=id")
    @Headers({"Content-Type: application/json", "Prefer: resolution=merge-duplicates"})
    Call<Void> uploadClasses(@Body List<ClassRequest> classes);

    // ── Classes — download (full restore on login) ──────────────────────
    // RLS guarantees this returns only rows where owner_id = auth.uid() of
    // the token attached by the interceptor — no query filter needed.
    @GET("rest/v1/classes")
    Call<List<ClassResponse>> getMyClasses();

    // ── Students — upload (backup) ──────────────────────────────────────
    @POST("rest/v1/students?on_conflict=id")
    @Headers({"Content-Type: application/json", "Prefer: resolution=merge-duplicates"})
    Call<Void> uploadStudents(@Body List<StudentRequest> students);

    // ── Students — download (full restore on login, by list of class ids) ─
    // RLS additionally verifies each returned row's class_id belongs to a
    // class owned by the caller — see students_select_via_class policy.
    @GET("rest/v1/students")
    Call<List<StudentResponse>> getStudentsByClassIds(
        @Query("class_id") String classIdInList // "in.(uuid1,uuid2,...)"
    );

    // ── Students — ALL students visible to the caller, no filter ─────────
    // For a teacher, RLS's "students_select_via_class" (001_schema.sql)
    // limits this to their own classes' rosters. For an admin, the
    // ADDITIONAL "students_select_admin" policy
    // (003_roles_and_academic_system.sql) makes this same shape of
    // unfiltered GET return every student in the system — used by
    // Teacher Management / Admin Dashboard to compute real counts.
    @GET("rest/v1/students")
    Call<List<StudentResponse>> getAllVisibleStudents();

    // ── Attendance — upload (backup) ─────────────────────────────────────
    @POST("rest/v1/attendance?on_conflict=student_id,class_id,date")
    @Headers({"Content-Type: application/json", "Prefer: resolution=merge-duplicates"})
    Call<Void> uploadAttendance(@Body List<AttendanceRequest> records);

    // ── NFC cards, sessions, scan logs — upload (Phase 6) ───────────────
    // Cards and sessions upsert by id (they have UPDATE policies).
    @POST("rest/v1/student_nfc_cards?on_conflict=id")
    @Headers({"Content-Type: application/json", "Prefer: resolution=merge-duplicates"})
    Call<Void> uploadNfcCards(@Body List<NfcCardRequest> cards);

    @POST("rest/v1/attendance_sessions?on_conflict=id")
    @Headers({"Content-Type: application/json", "Prefer: resolution=merge-duplicates"})
    Call<Void> uploadSessions(@Body List<AttendanceSessionRequest> sessions);

    // Scan logs are append-only in the cloud (no UPDATE policy). ignore-duplicates
    // makes a retry of an already-stored row a no-op instead of an error.
    @POST("rest/v1/nfc_scan_logs?on_conflict=id")
    @Headers({"Content-Type: application/json", "Prefer: resolution=ignore-duplicates"})
    Call<Void> uploadScanLogs(@Body List<NfcScanLogRequest> logs);

    // ── Attendance — download (full restore on login) ────────────────────
    @GET("rest/v1/attendance")
    Call<List<AttendanceResponse>> getMyAttendance();

    // ── Attendance — ALL attendance for a specific teacher (admin view) ──
    // Scoped by owner_id so an admin drilling into one teacher's courses
    // doesn't have to pull every attendance record in the whole system
    // into memory just to compute that one teacher's averages. For an
    // admin, "attendance_select_admin" (003_roles_and_academic_system.sql)
    // permits reading rows regardless of owner_id, so this filter is
    // purely a bandwidth/memory optimization, not a security boundary —
    // RLS is still what actually decides what an admin token can read.
    @GET("rest/v1/attendance")
    Call<List<AttendanceResponse>> getAttendanceByOwner(@Query("owner_id") String ownerIdEq); // "eq.<uuid>"

    // ── Profile — fetch the current user's display name ──────────────────
    // Used right after login/signup to confirm the profiles row exists and
    // to refresh the cached display name if it was ever edited.
    @GET("rest/v1/profiles")
    Call<List<ProfileResponse>> getMyProfile();

    // ── Enrollments — a logged-in student's own enrolled courses ─────────
    // Reads public.enrollments (a VIEW, see
    // supabase/003_roles_and_academic_system.sql), which is already scoped
    // by RLS on the underlying tables to only rows matching this student's
    // student_id_number — no query filter needed here, same pattern as
    // every other RLS-scoped GET in this interface.
    @GET("rest/v1/enrollments")
    Call<List<EnrollmentResponse>> getMyEnrollments();

    // ── System config — admin-tunable thresholds + study materials URL ───
    @GET("rest/v1/system_config")
    Call<List<SystemConfigResponse>> getSystemConfig();

    // ── Admin: promote/demote a teacher<->admin account ───────────────────
    // Calls the admin_set_staff_role(uuid, text) RPC (see
    // supabase/003_roles_and_academic_system.sql) rather than a raw UPDATE
    // — see that function's comment for why. PostgREST exposes SQL
    // functions at /rest/v1/rpc/{name}; the function itself re-verifies
    // the caller is an admin and refuses to touch student accounts, so
    // this is safe even if called from an unexpected place.
    @POST("rest/v1/rpc/admin_set_staff_role")
    @Headers({"Content-Type: application/json"})
    Call<Void> setStaffRole(@Body AdminSetStaffRoleRequest body);

    // ── Routines — weekly recurring class schedule ────────────────────────
    // Reads are open to admin (sees all), teacher (own), and enrolled
    // student (their courses) via "routines_select_relevant" RLS
    // (003_roles_and_academic_system.sql) — no query filter needed for a
    // student/teacher's own view, but admin screens filter client-side by
    // course/teacher the same way the course/roster drill-downs already do.
    @GET("rest/v1/routines")
    Call<List<RoutineResponse>> getAllVisibleRoutines();

    // Prefer: return=representation isn't set — a 201 with an empty body on
    // success is enough; a CONFLICT here (see ApiClient's error parsing
    // convention) means routines_no_teacher_overlap or
    // routines_no_room_overlap actually fired, i.e. a genuine double-booking
    // was correctly rejected by the database, not a client bug.
    @POST("rest/v1/routines")
    @Headers({"Content-Type: application/json"})
    Call<Void> createRoutine(@Body RoutineRequest body);

    @DELETE("rest/v1/routines")
    Call<Void> deleteRoutine(@Query("id") String idEq); // "eq.<uuid>"

    // ── Exams — dated exam schedule ────────────────────────────────────────
    @GET("rest/v1/exams")
    Call<List<ExamResponse>> getAllVisibleExams();

    @POST("rest/v1/exams")
    @Headers({"Content-Type: application/json"})
    Call<Void> createExam(@Body ExamRequest body);

    @DELETE("rest/v1/exams")
    Call<Void> deleteExam(@Query("id") String idEq); // "eq.<uuid>"
}
