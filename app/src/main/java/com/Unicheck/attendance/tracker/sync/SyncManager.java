// ===============================
// FILE: SyncManager.java
// PURPOSE: Two-way sync between local SQLite and Supabase.
//
// UPLOAD (backupAll): pushes every unsynced class, student, AND attendance
// record up to Supabase — not just attendance. Order matters: classes first
// (students reference class_id), then students (attendance references
// student_id), then attendance — so foreign keys never point at rows that
// don't exist yet on the server.
//
// DOWNLOAD (fullRestoreFromCloud): pulls every class, student, and
// attendance record this teacher owns down from Supabase and rebuilds the
// local cache from scratch. Runs right after login.
//
// SECURITY (Phase 3 migration): every network call below goes through
// ApiClient.getApi(context), whose interceptor automatically attaches the
// CURRENTLY logged-in user's Supabase access token as the Authorization
// header. Row Level Security on the server then guarantees uploads can only
// write rows owned by that same user and downloads can only return rows
// that user owns — regardless of what owner_id value the client puts in
// the request body, and with no ?owner_username=eq.X query filter needed
// on downloads any more (a previous version relied on that client-supplied
// filter as its only real access control, which is exactly the hole this
// migration closes).
// ===============================
package com.Unicheck.attendance.tracker.sync;

import android.content.Context;
import android.util.Log;

import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.AttendanceRecord;
import com.Unicheck.attendance.tracker.models.ClassModel;
import com.Unicheck.attendance.tracker.models.Student;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.AttendanceRequest;
import com.Unicheck.attendance.tracker.network.AttendanceSessionRequest;
import com.Unicheck.attendance.tracker.network.NfcCardRequest;
import com.Unicheck.attendance.tracker.network.NfcScanLogRequest;
import com.Unicheck.attendance.tracker.network.AttendanceResponse;
import com.Unicheck.attendance.tracker.network.ClassRequest;
import com.Unicheck.attendance.tracker.network.ClassResponse;
import com.Unicheck.attendance.tracker.network.PostgrestErrorParser;
import com.Unicheck.attendance.tracker.network.StudentRequest;
import com.Unicheck.attendance.tracker.network.StudentResponse;
import com.Unicheck.attendance.tracker.network.SupabaseApi;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SyncManager {
    private static final String TAG = "Sync";
    private final DatabaseHelper db;
    private final Context ctx;
    private final SupabaseApi api;

    public interface SyncCallback { void onSuccess(int count); void onFailure(String msg); }
    public interface RestoreCallback { void onSuccess(int classes, int students, int attendance); void onFailure(String msg); }

    public SyncManager(Context ctx){
        this.ctx = ctx.getApplicationContext();
        this.db = new DatabaseHelper(this.ctx);
        this.api = ApiClient.getApi(this.ctx);
    }

    // ════════════════════════════════════════════════════════════════
    // UPLOAD — full backup: classes, then students, then attendance
    // ════════════════════════════════════════════════════════════════

    public void backupAll(String ownerId, SyncCallback cb) {
        if (!NetworkUtils.isConnected(ctx)) { cb.onFailure("No internet. Connect and try again."); return; }
        db.clearSyncConflicts(ownerId); // retry every previously flagged conflict on each Upload
        uploadClasses(ownerId, cb);
    }

    private void uploadClasses(String ownerId, SyncCallback cb) {
        List<ClassModel> unsyncedClasses = db.getUnsyncedClasses(ownerId);
        if (unsyncedClasses.isEmpty()) { uploadStudents(ownerId, 0, cb); return; }

        List<ClassRequest> payload = new ArrayList<>();
        for (ClassModel c : unsyncedClasses)
            payload.add(new ClassRequest(c.getId(), c.getClassName(), c.getSection(), c.getOwnerId(), c.getCreatedAt()));

        api.uploadClasses(payload)
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                    if (resp.isSuccessful()) {
                        for (ClassModel c : unsyncedClasses) db.markClassUploaded(c.getId());
                        uploadStudents(ownerId, unsyncedClasses.size(), cb);
                    } else {
                        cb.onFailure(PostgrestErrorParser.parse(resp, "back up classes"));
                    }
                }
                @Override public void onFailure(Call<Void> call, Throwable t) {
                    cb.onFailure("Network error backing up classes: " + t.getMessage());
                }
            });
    }

    private void uploadStudents(String ownerId, int classesSynced, SyncCallback cb) {
        // Robustness: pull ALL students this teacher owns and upsert them to
        // Supabase, not just locally-unsynced ones, so an interrupted prior
        // sync (students marked synced locally but missing in the cloud)
        // can't leave attendance uploads pointing at a missing foreign key.
        List<Student> allStudents = db.getAllStudentsForOwner(ownerId);
        if (allStudents.isEmpty()) { uploadAttendance(ownerId, classesSynced, 0, cb); return; }

        List<StudentRequest> payload = new ArrayList<>();
        for (Student s : allStudents)
            payload.add(new StudentRequest(s.getId(), s.getStudentName(), s.getStudentIdNumber(), s.getClassId(), s.getCreatedAt()));

        api.uploadStudents(payload)
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                    if (resp.isSuccessful()) {
                        for (Student s : allStudents) db.markStudentUploaded(s.getId());
                        uploadAttendance(ownerId, classesSynced, allStudents.size(), cb);
                    } else {
                        cb.onFailure(PostgrestErrorParser.parse(resp, "back up students"));
                    }
                }
                @Override public void onFailure(Call<Void> call, Throwable t) {
                    cb.onFailure("Network error backing up students: " + t.getMessage());
                }
            });
    }

    private void uploadAttendance(String ownerId, int classesSynced, int studentsSynced, SyncCallback cb) {
        List<AttendanceRecord> unsynced = db.getUnsyncedAttendance(ownerId);
        if (unsynced.isEmpty()) { uploadNfcStage(ownerId, classesSynced + studentsSynced, cb); return; }

        List<AttendanceRequest> payload = new ArrayList<>();
        for (AttendanceRecord r : unsynced)
            payload.add(new AttendanceRequest(r.getStudentId(), r.getClassId(), r.getDate(), r.getStatus(), r.getOwnerId(), r.getCreatedAt()));

        api.uploadAttendance(payload)
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                    if (resp.isSuccessful()) {
                        List<Integer> ids = new ArrayList<>();
                        for (AttendanceRecord r : unsynced) ids.add(r.getId());
                        db.markBatchUploaded(ids);
                        uploadNfcStage(ownerId, classesSynced + studentsSynced + unsynced.size(), cb);
                    } else {
                        cb.onFailure(PostgrestErrorParser.parse(resp, "back up attendance"));
                    }
                }
                @Override public void onFailure(Call<Void> call, Throwable t) {
                    cb.onFailure("Network error backing up attendance: " + t.getMessage());
                }
            });
    }

    // ════════════════════════════════════════════════════════════════
    // UPLOAD — NFC cards, then attendance sessions, then scan logs (Phase 6).
    // Within each group the cloud has uniqueness rules (one active card per
    // student, one open session per class), so inactive/closed rows are sent
    // first. A replacement then never collides with the row it replaces.
    // Rows are marked uploaded only after the server accepts their batch.
    // Automatic retry is NOT implemented: sync runs when the user presses Upload.
    // ════════════════════════════════════════════════════════════════

    // Generic upload for one table group. A 409 means a constraint rejected the batch
    // (for example, a second active card or open session). The batch is then retried
    // one row at a time, so only the rows that conflict are flagged. Everything else
    // uploads. Any other failure stops the chain, as before.
    private interface RowCall<T> { Call<Void> send(List<T> rows); }
    private interface IdOf<T> { String idOf(T row); }

    private <T> void postTable(List<T> rows, RowCall<T> call, IdOf<T> idOf,
                               Consumer<List<String>> markUploaded, Consumer<List<String>> markConflict,
                               Runnable onOk, String what, SyncCallback cb) {
        if (rows.isEmpty()) { onOk.run(); return; }
        call.send(rows).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> c, Response<Void> resp) {
                if (resp.isSuccessful()) {
                    markUploaded.accept(idsOf(rows, idOf));
                    onOk.run();
                } else if (resp.code() == 409) {
                    isolateRows(rows, 0, call, idOf, markUploaded, markConflict, onOk, what, cb);
                } else {
                    cb.onFailure(PostgrestErrorParser.parse(resp, what));
                }
            }
            @Override public void onFailure(Call<Void> c, Throwable t) {
                cb.onFailure("Network error " + what + ": " + t.getMessage());
            }
        });
    }

    private <T> void isolateRows(List<T> rows, int i, RowCall<T> call, IdOf<T> idOf,
                                 Consumer<List<String>> markUploaded, Consumer<List<String>> markConflict,
                                 Runnable onOk, String what, SyncCallback cb) {
        if (i >= rows.size()) { onOk.run(); return; }
        List<T> one = Collections.singletonList(rows.get(i));
        List<String> id = Collections.singletonList(idOf.idOf(rows.get(i)));
        call.send(one).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> c, Response<Void> resp) {
                if (resp.isSuccessful()) {
                    markUploaded.accept(id);
                } else if (resp.code() == 409) {
                    markConflict.accept(id);
                } else {
                    cb.onFailure(PostgrestErrorParser.parse(resp, what));
                    return;
                }
                isolateRows(rows, i + 1, call, idOf, markUploaded, markConflict, onOk, what, cb);
            }
            @Override public void onFailure(Call<Void> c, Throwable t) {
                cb.onFailure("Network error " + what + ": " + t.getMessage());
            }
        });
    }

    private static <T> List<String> idsOf(List<T> rows, IdOf<T> idOf) {
        List<String> ids = new ArrayList<>();
        for (T r : rows) ids.add(idOf.idOf(r));
        return ids;
    }

    // Order: cards (inactive, then active), then sessions (closed, then open), then scan logs.
    private void uploadNfcStage(String ownerId, int soFar, SyncCallback cb) {
        List<NfcCardRequest> cards = db.getUnsyncedNfcCards(ownerId);
        List<NfcCardRequest> inactive = new ArrayList<>();
        List<NfcCardRequest> active = new ArrayList<>();
        for (NfcCardRequest c : cards) { if (c.isActive()) active.add(c); else inactive.add(c); }
        int total = soFar + cards.size();
        postTable(inactive, api::uploadNfcCards, NfcCardRequest::getId,
                db::markNfcCardsUploaded, db::markNfcCardsConflict,
                () -> postTable(active, api::uploadNfcCards, NfcCardRequest::getId,
                        db::markNfcCardsUploaded, db::markNfcCardsConflict,
                        () -> uploadSessionStage(ownerId, total, cb), "back up NFC cards", cb),
                "back up NFC cards", cb);
    }

    private void uploadSessionStage(String ownerId, int soFar, SyncCallback cb) {
        List<AttendanceSessionRequest> sessions = db.getUnsyncedSessions(ownerId);
        List<AttendanceSessionRequest> closed = new ArrayList<>();
        List<AttendanceSessionRequest> open = new ArrayList<>();
        for (AttendanceSessionRequest x : sessions) {
            if ("closed".equals(x.getStatus())) closed.add(x); else open.add(x);
        }
        int total = soFar + sessions.size();
        postTable(closed, api::uploadSessions, AttendanceSessionRequest::getId,
                db::markSessionsUploaded, db::markSessionsConflict,
                () -> postTable(open, api::uploadSessions, AttendanceSessionRequest::getId,
                        db::markSessionsUploaded, db::markSessionsConflict,
                        () -> uploadScanLogStage(ownerId, total, cb), "back up attendance sessions", cb),
                "back up attendance sessions", cb);
    }

    private void uploadScanLogStage(String ownerId, int soFar, SyncCallback cb) {
        List<NfcScanLogRequest> logs = db.getUnsyncedScanLogs(ownerId);
        int total = soFar + logs.size();
        postTable(logs, api::uploadScanLogs, NfcScanLogRequest::getId,
                db::markScanLogsUploaded, db::markScanLogsConflict,
                () -> cb.onSuccess(total), "back up scan logs", cb);
    }

    // ════════════════════════════════════════════════════════════════
    // DOWNLOAD — full restore: pulls everything this teacher owns from
    // Supabase and rebuilds the local cache. Runs after every successful
    // login so a fresh device (or a fresh local DB after re-login) always
    // ends up with the complete picture, not an empty dashboard.
    // ════════════════════════════════════════════════════════════════

    public void fullRestoreFromCloud(String ownerId, RestoreCallback cb) {
        if (!NetworkUtils.isConnected(ctx)) {
            // No internet right after login — whatever is already cached
            // locally from a previous session stays visible.
            cb.onFailure("No internet — showing locally cached data only.");
            return;
        }
        // Shared-device safety: if the LAST cached teacher on this device was
        // someone else, their leftover local rows must not bleed into this
        // teacher's dashboard. Only wipe when the owner id actually changed.
        String lastCachedOwnerId = db.getLastCachedOwnerId();
        if (lastCachedOwnerId != null && !lastCachedOwnerId.equals(ownerId)) {
            Log.d(TAG, "Different teacher detected on this device — clearing prior local cache.");
            db.wipeAllDataForOwner(lastCachedOwnerId);
        }
        db.setLastCachedOwnerId(ownerId);
        downloadClasses(cb);
    }

    private void downloadClasses(RestoreCallback cb) {
        // No ?owner filter — RLS's classes_select_own policy already
        // restricts this to rows owned by the token holder.
        api.getMyClasses()
            .enqueue(new Callback<List<ClassResponse>>() {
                @Override public void onResponse(Call<List<ClassResponse>> call, Response<List<ClassResponse>> resp) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        cb.onFailure(PostgrestErrorParser.parse(resp, "restore classes"));
                        return;
                    }
                    List<ClassResponse> classes = resp.body();
                    List<String> classIds = new ArrayList<>();
                    for (ClassResponse cr : classes) {
                        ClassModel m = new ClassModel();
                        m.setId(cr.getId()); m.setClassName(cr.getClassName()); m.setSection(cr.getSection());
                        m.setOwnerId(cr.getOwnerId()); m.setCreatedAt(cr.getCreatedAt());
                        db.upsertClassFromCloud(m);
                        classIds.add(cr.getId());
                    }
                    Log.d(TAG, "Restored " + classes.size() + " classes.");
                    if (classIds.isEmpty()) {
                        cb.onSuccess(0, 0, 0);
                    } else {
                        downloadStudents(classIds, classes.size(), cb);
                    }
                }
                @Override public void onFailure(Call<List<ClassResponse>> call, Throwable t) {
                    cb.onFailure("Network error restoring classes: " + t.getMessage());
                }
            });
    }

    private void downloadStudents(List<String> classIds, int classCount, RestoreCallback cb) {
        // PostgREST "in.()" filter syntax: in.(uuid1,uuid2,uuid3). This
        // filter is still needed (it's not an ownership check — RLS already
        // handles that) — it narrows the result to just the classes we care
        // about right now, same as before.
        StringBuilder sb = new StringBuilder("in.(");
        for (int i = 0; i < classIds.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(classIds.get(i));
        }
        sb.append(")");

        api.getStudentsByClassIds(sb.toString())
            .enqueue(new Callback<List<StudentResponse>>() {
                @Override public void onResponse(Call<List<StudentResponse>> call, Response<List<StudentResponse>> resp) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        cb.onFailure(PostgrestErrorParser.parse(resp, "restore students"));
                        return;
                    }
                    List<StudentResponse> students = resp.body();
                    for (StudentResponse sr : students) {
                        Student s = new Student();
                        s.setId(sr.getId()); s.setStudentName(sr.getStudentName());
                        s.setStudentIdNumber(sr.getStudentIdNumber()); s.setClassId(sr.getClassId());
                        s.setCreatedAt(sr.getCreatedAt());
                        db.upsertStudentFromCloud(s);
                    }
                    Log.d(TAG, "Restored " + students.size() + " students.");
                    downloadAttendance(classCount, students.size(), cb);
                }
                @Override public void onFailure(Call<List<StudentResponse>> call, Throwable t) {
                    cb.onFailure("Network error restoring students: " + t.getMessage());
                }
            });
    }

    private void downloadAttendance(int classCount, int studentCount, RestoreCallback cb) {
        // No ?owner filter — RLS's attendance_select_own policy already
        // restricts this to rows owned by the token holder.
        api.getMyAttendance()
            .enqueue(new Callback<List<AttendanceResponse>>() {
                @Override public void onResponse(Call<List<AttendanceResponse>> call, Response<List<AttendanceResponse>> resp) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        cb.onFailure(PostgrestErrorParser.parse(resp, "restore attendance"));
                        return;
                    }
                    List<AttendanceResponse> records = resp.body();
                    for (AttendanceResponse ar : records) {
                        AttendanceRecord r = new AttendanceRecord();
                        r.setStudentId(ar.getStudentId()); r.setClassId(ar.getClassId());
                        r.setDate(ar.getDate()); r.setStatus(ar.getStatus());
                        r.setOwnerId(ar.getOwnerId()); r.setCreatedAt(ar.getCreatedAt());
                        db.upsertAttendanceFromCloud(r);
                    }
                    Log.d(TAG, "Restored " + records.size() + " attendance records.");
                    cb.onSuccess(classCount, studentCount, records.size());
                }
                @Override public void onFailure(Call<List<AttendanceResponse>> call, Throwable t) {
                    cb.onFailure("Network error restoring attendance: " + t.getMessage());
                }
            });
    }
}
