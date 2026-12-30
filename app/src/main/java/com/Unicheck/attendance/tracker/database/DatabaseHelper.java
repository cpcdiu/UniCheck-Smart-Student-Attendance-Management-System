// ===============================
// FILE: DatabaseHelper.java
// PURPOSE: Local offline-first cache of Supabase data.
//
// DESIGN NOTES (read before modifying):
//
// 1. Every class/student/attendance row uses a CLIENT-GENERATED UUID as its
//    primary key (see UuidUtils), not a SQLite autoincrement int. This is
//    what makes cross-device sync possible: the same row has the same id
//    locally and in Supabase, forever, regardless of which device created it
//    or how many times the teacher logs in and out.
//
// 2. Ownership is anchored on the Supabase Auth user id (a UUID, same value
//    as auth.uid() server-side), stored in columns still named
//    "owner_username" for historical/schema-stability reasons — the COLUMN
//    NAME did not change, but its CONTENT is now a stable Supabase user id,
//    never a self-chosen username and never anything password-related. All
//    Java-level getters/setters on the model classes were renamed to
//    getOwnerId()/setOwnerId() to reflect this honestly, even though the
//    underlying SQLite column name is unchanged.
//
// 3. SECURITY (Phase 3 migration): this class NO LONGER stores any local
//    "users" table. A previous version cached the teacher's username AND
//    PLAINTEXT PASSWORD locally in SQLite for offline login — that table
//    and every method touching it has been removed entirely. Authentication
//    is now handled exclusively by Supabase Auth (see auth/ package);
//    nothing resembling a password ever reaches this class, this database
//    file, or any log statement.
//
// 4. classes and students carry their own `uploaded` flag, same as
//    attendance always did. "Upload to Supabase" backs up ALL THREE tables,
//    not just attendance.
//
// 5. UNIQUE(class_id, student_number) — student IDs are unique per class,
//    not globally, by design (confirmed requirement).
// ===============================
package com.Unicheck.attendance.tracker.database;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.util.Log;
import com.Unicheck.attendance.tracker.nfc.NfcCardRecord;
import com.Unicheck.attendance.tracker.nfc.NfcCardStore;
import com.Unicheck.attendance.tracker.nfc.ScanLog;
import com.Unicheck.attendance.tracker.nfc.ScanSession;
import com.Unicheck.attendance.tracker.nfc.ScanStore;
import com.Unicheck.attendance.tracker.network.AttendanceSessionRequest;
import com.Unicheck.attendance.tracker.network.NfcCardRequest;
import com.Unicheck.attendance.tracker.network.NfcScanLogRequest;
import com.Unicheck.attendance.tracker.models.AttendanceRecord;

import com.Unicheck.attendance.tracker.models.*;

import java.util.ArrayList;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper implements ScanStore {

    private static final String TAG = "DB";
    private static final String DB_NAME = "unicheck.db";
    // Bumped: removed the local "users" (plaintext password cache) table as
    // part of the Supabase Auth migration. onUpgrade() drops and recreates
    // everything except what's re-pulled from the cloud on next login — see
    // SyncManager.fullRestoreFromCloud, which already runs after every login
    // and repopulates classes/students/attendance from Supabase regardless.
    // v5 (Phase 4): adds the local nfc_cards table. The v4 -> v5 upgrade is
    // ADDITIVE ONLY. It must never drop attendance: rows with uploaded=0 are
    // offline attendance not yet synced to Supabase.
    // v6 (Phase 5): adds attendance_sessions and nfc_scan_logs. Additive only.
    // Never drops attendance. Rows with uploaded=0 exist only on this device.
    // v7 (conflict handling): adds sync_conflict to nfc_cards, attendance_sessions and
    // nfc_scan_logs. Additive only. Rows the cloud rejects are flagged, not dropped.
    private static final int    DB_VER  = 7;

    // Tables
    public static final String T_CLS   = "classes";
    public static final String T_STU   = "students";
    public static final String T_ATT   = "attendance";
    public static final String T_META  = "local_cache_meta";
    public static final String T_NFC   = "nfc_cards";
    public static final String T_SESS  = "attendance_sessions";
    public static final String T_SCAN  = "nfc_scan_logs";

    // classes — id is a UUID TEXT; CL_OWNER holds the Supabase auth user id
    public static final String CL_ID = "id", CL_NAME = "class_name", CL_SEC = "section",
                                CL_OWNER = "owner_username", CL_AT = "created_at", CL_UPL = "uploaded";

    // students — id is a UUID TEXT, class_id is a UUID TEXT FK
    public static final String ST_ID = "id", ST_NAME = "student_name",
                                ST_NUM = "student_id_number",
                                ST_CID = "class_id", ST_AT = "created_at", ST_UPL = "uploaded";

    // attendance — student_id/class_id are UUID TEXT FKs; AT_OWNER holds the Supabase auth user id
    public static final String AT_ID = "id", AT_SID = "student_id", AT_CID = "class_id",
                                AT_DATE = "date", AT_STATUS = "status",
                                AT_UPL = "uploaded", AT_AT = "created_at", AT_OWNER = "owner_username";

    // nfc_cards — local mirror of Supabase student_nfc_cards (Phase 4).
    // NFC_UID holds a normalized card identifier, never a secret.
    public static final String NFC_ID = "id", NFC_STU = "student_id", NFC_CID = "class_id",
                               NFC_UID = "card_identifier", NFC_TYPE = "card_type",
                               NFC_ACTIVE = "is_active", NFC_REG = "registered_at",
                               NFC_DEACT = "deactivated_at", NFC_UPL = "uploaded";

    // attendance_sessions / nfc_scan_logs (Phase 5).
    public static final String SS_ID = "id", SS_CID = "class_id", SS_OWNER = "owner_id",
                               SS_DATE = "session_date", SS_STATUS = "status",
                               SS_CREATED = "created_at", SS_CLOSED = "closed_at", SS_UPL = "uploaded";
    public static final String SL_ID = "id", SL_SESS = "session_id", SL_STU = "student_id",
                               SL_UID = "card_identifier", SL_AT = "scanned_at",
                               SL_STATUS = "scan_status", SL_DEV = "device_identifier", SL_UPL = "uploaded";

    // ── CREATE ───────────────────────────────────────────────────────────────
    private static final String SQL_CLS =
        "CREATE TABLE "+T_CLS+" ("+CL_ID+" TEXT PRIMARY KEY,"+
        CL_NAME+" TEXT NOT NULL,"+CL_SEC+" TEXT,"+CL_OWNER+" TEXT NOT NULL,"+
        CL_AT+" TEXT NOT NULL,"+CL_UPL+" INTEGER DEFAULT 0)";

    private static final String SQL_STU =
        "CREATE TABLE "+T_STU+" ("+ST_ID+" TEXT PRIMARY KEY,"+
        ST_NAME+" TEXT NOT NULL,"+ST_NUM+" TEXT NOT NULL,"+ST_CID+" TEXT NOT NULL,"+
        ST_AT+" TEXT NOT NULL,"+ST_UPL+" INTEGER DEFAULT 0,"+
        "UNIQUE("+ST_CID+","+ST_NUM+"))"; // unique PER CLASS, not globally

    private static final String SQL_ATT =
        "CREATE TABLE "+T_ATT+" ("+AT_ID+" INTEGER PRIMARY KEY AUTOINCREMENT,"+
        AT_SID+" TEXT NOT NULL,"+AT_CID+" TEXT NOT NULL,"+AT_DATE+" TEXT NOT NULL,"+
        AT_STATUS+" TEXT NOT NULL,"+AT_UPL+" INTEGER DEFAULT 0,"+AT_AT+" TEXT NOT NULL,"+
        AT_OWNER+" TEXT NOT NULL,"+
        "UNIQUE("+AT_SID+","+AT_CID+","+AT_DATE+"))";

    // Tiny key-value table, currently used only to remember which teacher's
    // data is cached locally — lets us detect "a different teacher just
    // logged in on this shared device" and clear stale leftovers safely
    // (see SyncManager.fullRestoreFromCloud). The value stored is now the
    // teacher's Supabase user id, not a username.
    private static final String SQL_META =
        "CREATE TABLE "+T_META+" (meta_key TEXT PRIMARY KEY, meta_value TEXT)";

    private static final String SQL_NFC =
        "CREATE TABLE IF NOT EXISTS "+T_NFC+" ("+NFC_ID+" TEXT PRIMARY KEY,"+
        NFC_STU+" TEXT NOT NULL,"+NFC_CID+" TEXT NOT NULL,"+NFC_UID+" TEXT NOT NULL,"+
        NFC_TYPE+" TEXT NOT NULL,"+NFC_ACTIVE+" INTEGER NOT NULL DEFAULT 1,"+
        NFC_REG+" TEXT NOT NULL,"+NFC_DEACT+" TEXT,"+NFC_UPL+" INTEGER DEFAULT 0)";

    // At most one ACTIVE card per physical card id, and one ACTIVE card per student.
    private static final String SQL_NFC_UID_IDX =
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_nfc_active_uid ON "+T_NFC+"("+NFC_UID+") WHERE "+NFC_ACTIVE+"=1";
    private static final String SQL_NFC_STU_IDX =
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_nfc_active_student ON "+T_NFC+"("+NFC_STU+") WHERE "+NFC_ACTIVE+"=1";

    private static final String SQL_SESS =
        "CREATE TABLE IF NOT EXISTS "+T_SESS+" ("+SS_ID+" TEXT PRIMARY KEY,"+
        SS_CID+" TEXT NOT NULL,"+SS_OWNER+" TEXT NOT NULL,"+SS_DATE+" TEXT NOT NULL,"+
        SS_STATUS+" TEXT NOT NULL DEFAULT 'open',"+SS_CREATED+" TEXT NOT NULL,"+
        SS_CLOSED+" TEXT,"+SS_UPL+" INTEGER DEFAULT 0)";
    // At most one OPEN session per class at a time.
    private static final String SQL_SESS_IDX =
        "CREATE UNIQUE INDEX IF NOT EXISTS idx_one_open_session ON "+T_SESS+"("+SS_CID+") WHERE "+SS_STATUS+"='open'";
    private static final String SQL_SCAN =
        "CREATE TABLE IF NOT EXISTS "+T_SCAN+" ("+SL_ID+" TEXT PRIMARY KEY,"+
        SL_SESS+" TEXT NOT NULL,"+SL_STU+" TEXT,"+SL_UID+" TEXT NOT NULL,"+
        SL_AT+" TEXT NOT NULL,"+SL_STATUS+" TEXT NOT NULL,"+SL_DEV+" TEXT,"+SL_UPL+" INTEGER DEFAULT 0)";

    /** v7: flags rows the cloud rejects (sync_conflict=1). Safe on fresh and upgraded installs. */
    private static void addSyncConflictColumns(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE nfc_cards ADD COLUMN sync_conflict INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE attendance_sessions ADD COLUMN sync_conflict INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE nfc_scan_logs ADD COLUMN sync_conflict INTEGER NOT NULL DEFAULT 0");
    }

    public DatabaseHelper(Context ctx) { super(ctx, DB_NAME, null, DB_VER); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL(SQL_CLS); db.execSQL(SQL_STU); db.execSQL(SQL_ATT); db.execSQL(SQL_META);
        db.execSQL(SQL_NFC); db.execSQL(SQL_NFC_UID_IDX); db.execSQL(SQL_NFC_STU_IDX);
        db.execSQL(SQL_SESS); db.execSQL(SQL_SESS_IDX); db.execSQL(SQL_SCAN);
        addSyncConflictColumns(db);
        Log.d(TAG, "DB created (v"+DB_VER+").");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int o, int n) {
        if (o < 4) {
            // Pre-v4 installs: schema changed shape (dropped local "users"
            // plaintext-password cache). Old local data cannot be migrated in
            // place, so rebuild clean. Anything already uploaded to Supabase
            // repopulates on next login via SyncManager.fullRestoreFromCloud.
            // Unchanged from the original behaviour for this path.
            db.execSQL("DROP TABLE IF EXISTS "+T_ATT);
            db.execSQL("DROP TABLE IF EXISTS "+T_STU);
            db.execSQL("DROP TABLE IF EXISTS "+T_CLS);
            db.execSQL("DROP TABLE IF EXISTS users"); // old table name, if upgrading from v3 or earlier
            db.execSQL("DROP TABLE IF EXISTS "+T_META);
            onCreate(db);
            return;
        }
        // v4 -> v5 (and any future additive step): NEVER drop existing tables.
        // Offline attendance with uploaded=0 exists only on this device.
        if (o < 5) {
            db.execSQL(SQL_NFC);
            db.execSQL(SQL_NFC_UID_IDX);
            db.execSQL(SQL_NFC_STU_IDX);
        }
        if (o < 6) {
            db.execSQL(SQL_SESS);
            db.execSQL(SQL_SESS_IDX);
            db.execSQL(SQL_SCAN);
        }
        if (o < 7) addSyncConflictColumns(db);
    }

    // ══════════════════════════════════════════════════════════════
    // CLASSES
    // ══════════════════════════════════════════════════════════════

    /** Inserts a brand-new class with a fresh UUID, uploaded=0 (pending backup). */
    public void insertClass(ClassModel m) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(CL_ID, m.getId());
        v.put(CL_NAME, m.getClassName()); v.put(CL_SEC, m.getSection());
        v.put(CL_OWNER, m.getOwnerId()); v.put(CL_AT, m.getCreatedAt());
        v.put(CL_UPL, m.isUploaded() ? 1 : 0);
        db.insert(T_CLS, null, v);
        db.close();
    }

    /** Insert-or-update by id — used when pulling classes down from Supabase. */
    public void upsertClassFromCloud(ClassModel m) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(CL_ID, m.getId());
        v.put(CL_NAME, m.getClassName()); v.put(CL_SEC, m.getSection());
        v.put(CL_OWNER, m.getOwnerId()); v.put(CL_AT, m.getCreatedAt());
        v.put(CL_UPL, 1); // came from cloud, so it's definitionally synced
        db.insertWithOnConflict(T_CLS, null, v, SQLiteDatabase.CONFLICT_REPLACE);
        db.close();
    }

    /** Delete class + all its students + their attendance records (cascade). */
    public void deleteClass(String classId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_ATT, AT_CID+"=?", new String[]{classId});
            db.delete(T_STU, ST_CID+"=?", new String[]{classId});
            db.delete(T_CLS, CL_ID+"=?",  new String[]{classId});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    public List<ClassModel> getClassesByOwner(String ownerId) {
        List<ClassModel> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_CLS, null, CL_OWNER+"=?", new String[]{ownerId}, null,null, CL_AT+" DESC");
        if (c.moveToFirst()) do { list.add(rowToClass(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    public ClassModel getClassById(String classId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_CLS, null, CL_ID+"=?", new String[]{classId}, null,null,null);
        ClassModel m = null; if (c.moveToFirst()) m = rowToClass(c); c.close(); db.close(); return m;
    }

    public List<ClassModel> getUnsyncedClasses(String ownerId) {
        List<ClassModel> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_CLS, null, CL_OWNER+"=? AND "+CL_UPL+"=0", new String[]{ownerId}, null,null,null);
        if (c.moveToFirst()) do { list.add(rowToClass(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    public void markClassUploaded(String classId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues(); v.put(CL_UPL, 1);
        db.update(T_CLS, v, CL_ID+"=?", new String[]{classId});
        db.close();
    }

    private ClassModel rowToClass(Cursor c) {
        ClassModel m = new ClassModel();
        m.setId(c.getString(c.getColumnIndexOrThrow(CL_ID)));
        m.setClassName(c.getString(c.getColumnIndexOrThrow(CL_NAME)));
        m.setSection(c.getString(c.getColumnIndexOrThrow(CL_SEC)));
        m.setOwnerId(c.getString(c.getColumnIndexOrThrow(CL_OWNER)));
        m.setCreatedAt(c.getString(c.getColumnIndexOrThrow(CL_AT)));
        m.setUploaded(c.getInt(c.getColumnIndexOrThrow(CL_UPL))==1);
        return m;
    }

    // ══════════════════════════════════════════════════════════════
    // STUDENTS
    // ══════════════════════════════════════════════════════════════

    public void insertStudent(Student s) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(ST_ID, s.getId());
        v.put(ST_NAME, s.getStudentName()); v.put(ST_NUM, s.getStudentIdNumber());
        v.put(ST_CID,  s.getClassId());     v.put(ST_AT, s.getCreatedAt());
        v.put(ST_UPL, s.isUploaded() ? 1 : 0);
        db.insert(T_STU, null, v);
        db.close();
    }

    /**
     * Inserts many students in a single transaction — used by the Excel/CSV
     * bulk-import flow in AddStudentActivity. A single transaction instead
     * of N separate insertStudent() calls avoids opening/closing the
     * database (and its implicit per-statement commit) once per row, which
     * would make importing a 60-row roster noticeably slow and hammer the
     * device's flash storage with far more fsync calls than necessary.
     */
    public void insertStudentsBatch(List<Student> students) {
        if (students == null || students.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Student s : students) {
                ContentValues v = new ContentValues();
                v.put(ST_ID, s.getId());
                v.put(ST_NAME, s.getStudentName()); v.put(ST_NUM, s.getStudentIdNumber());
                v.put(ST_CID,  s.getClassId());     v.put(ST_AT, s.getCreatedAt());
                v.put(ST_UPL, s.isUploaded() ? 1 : 0);
                db.insert(T_STU, null, v);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            db.close();
        }
    }

    /** Insert-or-update by id — used when pulling students down from Supabase. */
    public void upsertStudentFromCloud(Student s) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put(ST_ID, s.getId());
        v.put(ST_NAME, s.getStudentName()); v.put(ST_NUM, s.getStudentIdNumber());
        v.put(ST_CID,  s.getClassId());     v.put(ST_AT, s.getCreatedAt());
        v.put(ST_UPL, 1);
        db.insertWithOnConflict(T_STU, null, v, SQLiteDatabase.CONFLICT_REPLACE);
        db.close();
    }

    /** Checks for a duplicate student ID number WITHIN one class (per-class uniqueness). */
    public boolean studentIdExistsInClass(String classId, String studentIdNumber) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_STU, new String[]{ST_ID},
                ST_CID+"=? AND "+ST_NUM+"=?", new String[]{classId, studentIdNumber}, null,null,null);
        boolean exists = c.getCount() > 0; c.close(); db.close(); return exists;
    }

    /**
     * All student ID numbers already in this class, as a Set — used by the
     * Excel/CSV bulk-import flow to dedupe an entire spreadsheet against the
     * existing roster in ONE query instead of calling
     * studentIdExistsInClass() once per imported row (which would mean a
     * separate SQLite query per row of a 60+ row spreadsheet).
     */
    public java.util.Set<String> getStudentIdNumbersInClass(String classId) {
        java.util.Set<String> set = new java.util.HashSet<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_STU, new String[]{ST_NUM}, ST_CID+"=?", new String[]{classId}, null, null, null);
        if (c.moveToFirst()) {
            do { set.add(c.getString(c.getColumnIndexOrThrow(ST_NUM))); } while (c.moveToNext());
        }
        c.close(); db.close();
        return set;
    }

    /** Delete a student and all their attendance records. */
    public void deleteStudent(String studentId, String classId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_ATT, AT_SID+"=? AND "+AT_CID+"=?", new String[]{studentId, classId});
            db.delete(T_STU, ST_ID+"=?", new String[]{studentId});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    public List<Student> getStudentsByClass(String classId) {
        List<Student> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_STU, null, ST_CID+"=?", new String[]{classId}, null,null, ST_NUM+" ASC");
        if (c.moveToFirst()) do { list.add(rowToStudent(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    public List<Student> searchStudents(String classId, String q) {
        List<Student> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String like = "%"+q+"%";
        Cursor c = db.query(T_STU, null, ST_CID+"=? AND ("+ST_NAME+" LIKE ? OR "+ST_NUM+" LIKE ?)",
                new String[]{classId, like, like}, null,null, ST_NUM+" ASC");
        if (c.moveToFirst()) do { list.add(rowToStudent(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    public int getStudentCount(String classId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_STU, new String[]{"COUNT(*)"}, ST_CID+"=?", new String[]{classId}, null,null,null);
        int n=0; if (c.moveToFirst()) n=c.getInt(0); c.close(); db.close(); return n;
    }

    public List<Student> getUnsyncedStudents(String classId) {
        List<Student> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_STU, null, ST_CID+"=? AND "+ST_UPL+"=0", new String[]{classId}, null,null,null);
        if (c.moveToFirst()) do { list.add(rowToStudent(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    /** All unsynced students across every class owned by this teacher (for full backup). */
    public List<Student> getAllUnsyncedStudentsForOwner(String ownerId) {
        List<Student> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT s.* FROM "+T_STU+" s JOIN "+T_CLS+" c ON s."+ST_CID+"=c."+CL_ID+
                     " WHERE c."+CL_OWNER+"=? AND s."+ST_UPL+"=0";
        Cursor c = db.rawQuery(sql, new String[]{ownerId});
        if (c.moveToFirst()) do { list.add(rowToStudent(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    /** All students (synced or unsynced) across every class owned by this teacher. */
    public List<Student> getAllStudentsForOwner(String ownerId) {
        List<Student> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT s.* FROM " + T_STU + " s JOIN " + T_CLS + " c ON s." + ST_CID + "=c." + CL_ID +
                     " WHERE c." + CL_OWNER + "=?";
        Cursor c = db.rawQuery(sql, new String[]{ownerId});
        if (c.moveToFirst()) do { list.add(rowToStudent(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    public void markStudentUploaded(String studentId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues(); v.put(ST_UPL, 1);
        db.update(T_STU, v, ST_ID+"=?", new String[]{studentId});
        db.close();
    }

    private Student rowToStudent(Cursor c) {
        Student s = new Student();
        s.setId(c.getString(c.getColumnIndexOrThrow(ST_ID)));
        s.setStudentName(c.getString(c.getColumnIndexOrThrow(ST_NAME)));
        s.setStudentIdNumber(c.getString(c.getColumnIndexOrThrow(ST_NUM)));
        s.setClassId(c.getString(c.getColumnIndexOrThrow(ST_CID)));
        s.setCreatedAt(c.getString(c.getColumnIndexOrThrow(ST_AT)));
        s.setUploaded(c.getInt(c.getColumnIndexOrThrow(ST_UPL))==1);
        return s;
    }

    // ══════════════════════════════════════════════════════════════
    // ATTENDANCE
    // ══════════════════════════════════════════════════════════════

    public void upsertAttendance(AttendanceRecord r) {
        SQLiteDatabase db = getWritableDatabase();
        Cursor c = db.query(T_ATT, new String[]{AT_ID},
                AT_SID+"=? AND "+AT_CID+"=? AND "+AT_DATE+"=?",
                new String[]{r.getStudentId(), r.getClassId(), r.getDate()}, null,null,null);
        if (c.moveToFirst()) {
            int eid = c.getInt(c.getColumnIndexOrThrow(AT_ID)); c.close();
            ContentValues v = new ContentValues(); v.put(AT_STATUS, r.getStatus()); v.put(AT_UPL, 0);
            db.update(T_ATT, v, AT_ID+"=?", new String[]{String.valueOf(eid)});
        } else {
            c.close();
            ContentValues v = new ContentValues();
            v.put(AT_SID, r.getStudentId()); v.put(AT_CID, r.getClassId());
            v.put(AT_DATE, r.getDate());     v.put(AT_STATUS, r.getStatus());
            v.put(AT_UPL, 0);               v.put(AT_AT, r.getCreatedAt());
            v.put(AT_OWNER, r.getOwnerId());
            db.insert(T_ATT, null, v);
        }
        db.close();
    }

    /** Insert-or-update by (student,class,date) — used when pulling attendance down from Supabase. */
    public void upsertAttendanceFromCloud(AttendanceRecord r) {
        SQLiteDatabase db = getWritableDatabase();
        Cursor c = db.query(T_ATT, new String[]{AT_ID},
                AT_SID+"=? AND "+AT_CID+"=? AND "+AT_DATE+"=?",
                new String[]{r.getStudentId(), r.getClassId(), r.getDate()}, null,null,null);
        if (c.moveToFirst()) {
            int eid = c.getInt(c.getColumnIndexOrThrow(AT_ID)); c.close();
            ContentValues v = new ContentValues();
            v.put(AT_STATUS, r.getStatus()); v.put(AT_UPL, 1); v.put(AT_OWNER, r.getOwnerId());
            db.update(T_ATT, v, AT_ID+"=?", new String[]{String.valueOf(eid)});
        } else {
            c.close();
            ContentValues v = new ContentValues();
            v.put(AT_SID, r.getStudentId()); v.put(AT_CID, r.getClassId());
            v.put(AT_DATE, r.getDate());     v.put(AT_STATUS, r.getStatus());
            v.put(AT_UPL, 1);               v.put(AT_AT, r.getCreatedAt());
            v.put(AT_OWNER, r.getOwnerId());
            db.insert(T_ATT, null, v);
        }
        db.close();
    }

    public String getAttendanceStatus(String studentId, String classId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_ATT, new String[]{AT_STATUS},
                AT_SID+"=? AND "+AT_CID+"=? AND "+AT_DATE+"=?",
                new String[]{studentId, classId, date}, null,null,null);
        String s = null; if (c.moveToFirst()) s = c.getString(0); c.close(); db.close(); return s;
    }

    public List<AttendanceRecord> getUnsyncedAttendance(String ownerId) {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_ATT, null, AT_OWNER+"=? AND "+AT_UPL+"=0",
                new String[]{ownerId}, null,null, AT_AT+" ASC");
        if (c.moveToFirst()) do { list.add(rowToAttendance(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    public int getUnsyncedCount(String ownerId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_ATT, new String[]{"COUNT(*)"},
                AT_OWNER+"=? AND "+AT_UPL+"=0", new String[]{ownerId}, null,null,null);
        int n=0; if (c.moveToFirst()) n=c.getInt(0); c.close(); db.close(); return n;
    }

    public void markBatchUploaded(List<Integer> ids) {
        SQLiteDatabase db = getWritableDatabase(); db.beginTransaction();
        try {
            ContentValues v = new ContentValues(); v.put(AT_UPL, 1);
            for (int id : ids) db.update(T_ATT, v, AT_ID+"=?", new String[]{String.valueOf(id)});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    // ── Per-student summary for a class (percentage)
    public List<StudentAttendanceSummary> getAttendanceSummary(String classId) {
        List<StudentAttendanceSummary> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT s."+ST_ID+",s."+ST_NAME+",s."+ST_NUM+","
            +"COUNT(a."+AT_ID+") AS total,"
            +"SUM(CASE WHEN a."+AT_STATUS+"='present' THEN 1 ELSE 0 END) AS present "
            +"FROM "+T_STU+" s LEFT JOIN "+T_ATT+" a "
            +"ON s."+ST_ID+"=a."+AT_SID+" AND a."+AT_CID+"=? "
            +"WHERE s."+ST_CID+"=? GROUP BY s."+ST_ID+" ORDER BY s."+ST_NUM+" ASC";
        Cursor c = db.rawQuery(sql, new String[]{classId, classId});
        if (c.moveToFirst()) do {
            StudentAttendanceSummary s = new StudentAttendanceSummary();
            s.setStudentId(c.getString(0)); s.setStudentName(c.getString(1)); s.setRollNumber(c.getString(2));
            int tot=c.getInt(3), pre=c.getInt(4);
            s.setTotalDays(tot); s.setPresentDays(pre);
            s.setPercentage(tot>0?(float)pre/tot*100f:0f);
            list.add(s);
        } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    // ── Total distinct dates attendance was taken for a class (i.e. how many
    // sessions were actually conducted), regardless of any single student's
    // presence/absence on each date — used as the report header's "Total
    // Sessions Conducted" figure (Feature: PDF class report).
    public int getSessionCountForClass(String classId) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.rawQuery(
                "SELECT COUNT(DISTINCT " + AT_DATE + ") FROM " + T_ATT + " WHERE " + AT_CID + "=?",
                new String[]{classId});
        int n = 0; if (c.moveToFirst()) n = c.getInt(0); c.close(); db.close(); return n;
    }

    // ── History: distinct dates that have attendance for a teacher's classes
    public List<String> getAttendanceDates(String ownerId) {
        List<String> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(true, T_ATT, new String[]{AT_DATE},
                AT_OWNER+"=?", new String[]{ownerId}, null,null, AT_DATE+" DESC", null);
        if (c.moveToFirst()) do { list.add(c.getString(0)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    // ── History: classes that have attendance on a given date
    public List<ClassModel> getClassesForDate(String ownerId, String date) {
        List<ClassModel> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT DISTINCT c.* FROM "+T_CLS+" c "
            +"JOIN "+T_ATT+" a ON c."+CL_ID+"=a."+AT_CID+" "
            +"WHERE c."+CL_OWNER+"=? AND a."+AT_DATE+"=?";
        Cursor c = db.rawQuery(sql, new String[]{ownerId, date});
        if (c.moveToFirst()) do { list.add(rowToClass(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    // ── History: student day status for a class+date (joined)
    public List<StudentDayStatus> getStudentDayStatus(String classId, String date) {
        List<StudentDayStatus> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT s."+ST_ID+",s."+ST_NAME+",s."+ST_NUM+","
            +"COALESCE(a."+AT_STATUS+",'not_marked') AS day_status "
            +"FROM "+T_STU+" s LEFT JOIN "+T_ATT+" a "
            +"ON s."+ST_ID+"=a."+AT_SID+" AND a."+AT_CID+"=? AND a."+AT_DATE+"=? "
            +"WHERE s."+ST_CID+"=? ORDER BY s."+ST_NUM+" ASC";
        Cursor c = db.rawQuery(sql, new String[]{classId, date, classId});
        if (c.moveToFirst()) do {
            StudentDayStatus sds = new StudentDayStatus();
            sds.setStudentId(c.getString(0)); sds.setStudentName(c.getString(1));
            sds.setStudentIdNumber(c.getString(2)); sds.setStatus(c.getString(3));
            list.add(sds);
        } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    // ── Count students marked in a class on a date
    public int getMarkedCount(String classId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_ATT, new String[]{"COUNT(*)"},
                AT_CID+"=? AND "+AT_DATE+"=?", new String[]{classId, date}, null,null,null);
        int n=0; if (c.moveToFirst()) n=c.getInt(0); c.close(); db.close(); return n;
    }

    // ── Dashboard stats
    public int getTotalStudentsForTeacher(String ownerId) {
        SQLiteDatabase db = getReadableDatabase();
        String sql = "SELECT COUNT(*) FROM "+T_STU+" s JOIN "+T_CLS+" c ON s."+ST_CID+"=c."+CL_ID+" WHERE c."+CL_OWNER+"=?";
        Cursor c = db.rawQuery(sql, new String[]{ownerId});
        int n=0; if (c.moveToFirst()) n=c.getInt(0); c.close(); db.close(); return n;
    }

    public int getTodayAttendanceCount(String ownerId, String date) {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_ATT, new String[]{"COUNT(*)"},
                AT_OWNER+"=? AND "+AT_DATE+"=?", new String[]{ownerId, date}, null,null,null);
        int n=0; if (c.moveToFirst()) n=c.getInt(0); c.close(); db.close(); return n;
    }

    /**
     * Every attendance record for one student in one class, oldest first —
     * used for the individual student attendance-history PDF. Unlike
     * getAttendanceSummary() (which aggregates into one row per student),
     * this returns every date/status pair so the report can list full
     * chronological history.
     */
    public List<AttendanceRecord> getStudentAttendanceHistory(String studentId, String classId) {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_ATT, null,
                AT_SID + "=? AND " + AT_CID + "=?", new String[]{studentId, classId},
                null, null, AT_DATE + " ASC, " + AT_AT + " ASC");
        if (c.moveToFirst()) do { list.add(rowToAttendance(c)); } while (c.moveToNext());
        c.close(); db.close(); return list;
    }

    private AttendanceRecord rowToAttendance(Cursor c) {
        AttendanceRecord r = new AttendanceRecord();
        r.setId(c.getInt(c.getColumnIndexOrThrow(AT_ID)));
        r.setStudentId(c.getString(c.getColumnIndexOrThrow(AT_SID)));
        r.setClassId(c.getString(c.getColumnIndexOrThrow(AT_CID)));
        r.setDate(c.getString(c.getColumnIndexOrThrow(AT_DATE)));
        r.setStatus(c.getString(c.getColumnIndexOrThrow(AT_STATUS)));
        r.setUploaded(c.getInt(c.getColumnIndexOrThrow(AT_UPL))==1);
        r.setCreatedAt(c.getString(c.getColumnIndexOrThrow(AT_AT)));
        r.setOwnerId(c.getString(c.getColumnIndexOrThrow(AT_OWNER)));
        return r;
    }

    // ══════════════════════════════════════════════════════════════
    // LOCAL CACHE METADATA — tracks which teacher's data is currently
    // cached on this device (shared-device safety, see SyncManager).
    // The value stored is the teacher's Supabase user id, not a username.
    // ══════════════════════════════════════════════════════════════

    private static final String META_LAST_OWNER_ID = "last_cached_owner_id";

    public String getLastCachedOwnerId() {
        SQLiteDatabase db = getReadableDatabase();
        Cursor c = db.query(T_META, new String[]{"meta_value"}, "meta_key=?",
                new String[]{META_LAST_OWNER_ID}, null, null, null);
        String v = null;
        if (c.moveToFirst()) v = c.getString(0);
        c.close(); db.close(); return v;
    }

    public void setLastCachedOwnerId(String ownerId) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues v = new ContentValues();
        v.put("meta_key", META_LAST_OWNER_ID);
        v.put("meta_value", ownerId);
        db.insertWithOnConflict(T_META, null, v, SQLiteDatabase.CONFLICT_REPLACE);
        db.close();
    }

    // ══════════════════════════════════════════════════════════════
    // WIPE LOCAL CACHE (used before a fresh pull-down sync on login,
    // so stale local rows from a different teacher's prior session on
    // this same device never bleed into the newly logged-in teacher's view)
    // ══════════════════════════════════════════════════════════════
    public void wipeAllDataForOwner(String ownerId) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(T_ATT, AT_OWNER+"=?", new String[]{ownerId});
            db.execSQL("DELETE FROM "+T_STU+" WHERE "+ST_CID+" IN (SELECT "+CL_ID+" FROM "+T_CLS+" WHERE "+CL_OWNER+"=?)",
                    new String[]{ownerId});
            db.delete(T_CLS, CL_OWNER+"=?", new String[]{ownerId});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); db.close(); }
    }

    // ══════════════════════════════════════════════════════════════
    // NFC CARDS (Phase 4) — implements NfcCardStore for CardRegistry.
    // ══════════════════════════════════════════════════════════════

    @Override public String findActiveCardOwner(String cardIdentifier) {
        Cursor c = getReadableDatabase().query(T_NFC, new String[]{NFC_STU},
                NFC_UID+"=? AND "+NFC_ACTIVE+"=1", new String[]{cardIdentifier}, null, null, null);
        try { return c.moveToFirst() ? c.getString(0) : null; } finally { c.close(); }
    }

    @Override public String findActiveCardRowIdForStudent(String studentId) {
        Cursor c = getReadableDatabase().query(T_NFC, new String[]{NFC_ID},
                NFC_STU+"=? AND "+NFC_ACTIVE+"=1", new String[]{studentId}, null, null, null);
        try { return c.moveToFirst() ? c.getString(0) : null; } finally { c.close(); }
    }

    @Override public void deactivateCard(String cardRowId, String deactivatedAt) {
        ContentValues v = new ContentValues();
        v.put(NFC_ACTIVE, 0);
        v.put(NFC_DEACT, deactivatedAt);
        v.put(NFC_UPL, 0); // changed locally, so it needs syncing
        getWritableDatabase().update(T_NFC, v, NFC_ID+"=?", new String[]{cardRowId});
    }

    @Override public void insertCard(NfcCardRecord r) {
        ContentValues v = new ContentValues();
        v.put(NFC_ID, r.id);
        v.put(NFC_STU, r.studentId);
        v.put(NFC_CID, r.classId);
        v.put(NFC_UID, r.cardIdentifier);
        v.put(NFC_TYPE, r.cardType);
        v.put(NFC_ACTIVE, 1);
        v.put(NFC_REG, r.registeredAt);
        v.put(NFC_UPL, 0);
        // Throws SQLiteConstraintException if the partial unique indexes are violated.
        getWritableDatabase().insertOrThrow(T_NFC, null, v);
    }

    @Override public void runInTransaction(Runnable work) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            work.run();
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ══════════════════════════════════════════════════════════════
    // ATTENDANCE SESSIONS & SCANS (Phase 5) — implements ScanStore.
    // None of these close the connection, so they are safe inside a transaction.
    // ══════════════════════════════════════════════════════════════

    /** Starts a session for a class and date. Fails if one is already open for that class. */
    public ScanSession createSession(String id, String classId, String ownerId, String date, String nowDateTime) {
        ContentValues v = new ContentValues();
        v.put(SS_ID, id); v.put(SS_CID, classId); v.put(SS_OWNER, ownerId);
        v.put(SS_DATE, date); v.put(SS_STATUS, "open"); v.put(SS_CREATED, nowDateTime); v.put(SS_UPL, 0);
        getWritableDatabase().insertOrThrow(T_SESS, null, v);
        return new ScanSession(id, classId, ownerId, date, true);
    }

    /** @return the open session for this class, or null. */
    public ScanSession findOpenSessionForClass(String classId) {
        Cursor c = getReadableDatabase().query(T_SESS,
                new String[]{SS_ID, SS_CID, SS_OWNER, SS_DATE},
                SS_CID+"=? AND "+SS_STATUS+"='open'", new String[]{classId}, null, null, null);
        try {
            if (!c.moveToFirst()) return null;
            return new ScanSession(c.getString(0), c.getString(1), c.getString(2), c.getString(3), true);
        } finally { c.close(); }
    }

    public void closeSession(String sessionId, String nowDateTime) {
        ContentValues v = new ContentValues();
        v.put(SS_STATUS, "closed"); v.put(SS_CLOSED, nowDateTime); v.put(SS_UPL, 0);
        getWritableDatabase().update(T_SESS, v, SS_ID+"=?", new String[]{sessionId});
    }

    /** Students of this class with attendance status present on the given date. */
    public int countPresentForClassOnDate(String classId, String date) {
        Cursor c = getReadableDatabase().query(T_ATT, new String[]{"COUNT(*)"},
                AT_CID+"=? AND "+AT_DATE+"=? AND "+AT_STATUS+"='present'",
                new String[]{classId, date}, null, null, null);
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }

    /** Most recent scans for a session, newest first. */
    public List<ScanLog> listScanLogs(String sessionId, int limit) {
        List<ScanLog> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query(T_SCAN,
                new String[]{SL_ID, SL_SESS, SL_STU, SL_UID, SL_AT, SL_STATUS, SL_DEV},
                SL_SESS+"=?", new String[]{sessionId}, null, null,
                SL_AT+" DESC, rowid DESC", String.valueOf(limit));
        try {
            while (c.moveToNext()) {
                out.add(new ScanLog(c.getString(0), c.getString(1), c.isNull(2) ? null : c.getString(2),
                        c.getString(3), c.getString(4), c.getString(5), c.getString(6)));
            }
        } finally { c.close(); }
        return out;
    }

    @Override public ScanSession findSession(String sessionId) {
        Cursor c = getReadableDatabase().query(T_SESS,
                new String[]{SS_ID, SS_CID, SS_OWNER, SS_DATE, SS_STATUS},
                SS_ID+"=?", new String[]{sessionId}, null, null, null);
        try {
            if (!c.moveToFirst()) return null;
            return new ScanSession(c.getString(0), c.getString(1), c.getString(2), c.getString(3),
                    "open".equals(c.getString(4)));
        } finally { c.close(); }
    }

    @Override public boolean studentBelongsToClass(String studentId, String classId) {
        Cursor c = getReadableDatabase().query(T_STU, new String[]{ST_ID},
                ST_ID+"=? AND "+ST_CID+"=?", new String[]{studentId, classId}, null, null, null);
        try { return c.moveToFirst(); } finally { c.close(); }
    }

    @Override public String findAttendanceStatus(String studentId, String classId, String date) {
        Cursor c = getReadableDatabase().query(T_ATT, new String[]{AT_STATUS},
                AT_SID+"=? AND "+AT_CID+"=? AND "+AT_DATE+"=?",
                new String[]{studentId, classId, date}, null, null, null);
        try { return c.moveToFirst() ? c.getString(0) : null; } finally { c.close(); }
    }

    /**
     * Writes present status through the existing attendance path, so sync and the
     * UNIQUE(student, class, date) constraint apply. This calls upsertAttendance,
     * which closes the connection, so it must NOT run inside runInTransaction.
     */
    @Override public void markPresent(String studentId, String classId, String date,
                                      String ownerId, String nowDateTime) {
        AttendanceRecord r = new AttendanceRecord();
        r.setStudentId(studentId);
        r.setClassId(classId);
        r.setDate(date);
        r.setStatus("present");
        r.setCreatedAt(nowDateTime);
        r.setOwnerId(ownerId);
        upsertAttendance(r);
    }

    @Override public void appendScanLog(ScanLog log) {
        ContentValues v = new ContentValues();
        v.put(SL_ID, log.id); v.put(SL_SESS, log.sessionId);
        if (log.studentId != null) v.put(SL_STU, log.studentId); else v.putNull(SL_STU);
        v.put(SL_UID, log.cardIdentifier); v.put(SL_AT, log.scannedAt);
        v.put(SL_STATUS, log.scanStatus); v.put(SL_DEV, log.deviceIdentifier); v.put(SL_UPL, 0);
        getWritableDatabase().insertOrThrow(T_SCAN, null, v);
    }

    // ══════════════════════════════════════════════════════════════
    // NFC / SESSION SYNC QUERIES (Phase 6). Each returns only rows with uploaded=0
    // for this owner. Owner comes from the parent class or session, because
    // nfc_cards and nfc_scan_logs have no owner column locally.
    // ══════════════════════════════════════════════════════════════

    public List<NfcCardRequest> getUnsyncedNfcCards(String ownerId) {
        List<NfcCardRequest> out = new ArrayList<>();
        String sql = "SELECT n."+NFC_ID+", n."+NFC_STU+", n."+NFC_CID+", n."+NFC_UID+", n."+NFC_TYPE+
                ", n."+NFC_ACTIVE+", n."+NFC_REG+", n."+NFC_DEACT+
                " FROM "+T_NFC+" n JOIN "+T_CLS+" c ON c."+CL_ID+" = n."+NFC_CID+
                " WHERE c."+CL_OWNER+" = ? AND n."+NFC_UPL+" = 0 AND n.sync_conflict = 0";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[]{ownerId});
        try {
            while (c.moveToNext()) {
                out.add(new NfcCardRequest(c.getString(0), c.getString(1), c.getString(2), ownerId,
                        c.getString(3), c.getString(4), c.getInt(5) == 1, c.getString(6),
                        c.isNull(7) ? null : c.getString(7)));
            }
        } finally { c.close(); }
        return out;
    }

    public void markNfcCardsUploaded(List<String> ids) { markRowsUploaded(T_NFC, NFC_ID, ids); }

    public List<AttendanceSessionRequest> getUnsyncedSessions(String ownerId) {
        List<AttendanceSessionRequest> out = new ArrayList<>();
        Cursor c = getReadableDatabase().query(T_SESS,
                new String[]{SS_ID, SS_CID, SS_OWNER, SS_DATE, SS_STATUS, SS_CREATED, SS_CLOSED},
                SS_OWNER+"=? AND "+SS_UPL+"=0 AND sync_conflict=0", new String[]{ownerId}, null, null, null);
        try {
            while (c.moveToNext()) {
                out.add(new AttendanceSessionRequest(c.getString(0), c.getString(1), ownerId,
                        c.getString(3), c.getString(4), c.getString(5),
                        c.isNull(6) ? null : c.getString(6)));
            }
        } finally { c.close(); }
        return out;
    }

    public void markSessionsUploaded(List<String> ids) { markRowsUploaded(T_SESS, SS_ID, ids); }

    public List<NfcScanLogRequest> getUnsyncedScanLogs(String ownerId) {
        List<NfcScanLogRequest> out = new ArrayList<>();
        String sql = "SELECT l."+SL_ID+", l."+SL_SESS+", l."+SL_STU+", l."+SL_UID+", l."+SL_AT+
                ", l."+SL_STATUS+", l."+SL_DEV+
                " FROM "+T_SCAN+" l JOIN "+T_SESS+" s ON s."+SS_ID+" = l."+SL_SESS+
                " WHERE s."+SS_OWNER+" = ? AND l."+SL_UPL+" = 0 AND l.sync_conflict = 0";
        Cursor c = getReadableDatabase().rawQuery(sql, new String[]{ownerId});
        try {
            while (c.moveToNext()) {
                out.add(new NfcScanLogRequest(c.getString(0), c.getString(1),
                        c.isNull(2) ? null : c.getString(2), c.getString(3), c.getString(4),
                        c.getString(5), c.isNull(6) ? null : c.getString(6)));
            }
        } finally { c.close(); }
        return out;
    }

    public void markScanLogsUploaded(List<String> ids) { markRowsUploaded(T_SCAN, SL_ID, ids); }

    private void markRowsUploaded(String table, String idCol, List<String> ids) {
        if (ids.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("uploaded", 1);
            for (String id : ids) db.update(table, v, idCol+"=?", new String[]{id});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    // ══════════════════════════════════════════════════════════════
    // SYNC CONFLICTS (v7). A conflict is a row the cloud rejected with a constraint
    // error (HTTP 409), for example a second active card for the same id. Conflicted
    // rows stay local and are excluded from the next uploads. They are flagged, never
    // deleted. Each Upload clears the flags first, so every conflict is retried.
    // ══════════════════════════════════════════════════════════════

    public void markNfcCardsConflict(List<String> ids) { markRowsConflict(T_NFC, NFC_ID, ids); }
    public void markSessionsConflict(List<String> ids) { markRowsConflict(T_SESS, SS_ID, ids); }
    public void markScanLogsConflict(List<String> ids) { markRowsConflict(T_SCAN, SL_ID, ids); }

    private void markRowsConflict(String table, String idCol, List<String> ids) {
        if (ids.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues v = new ContentValues();
            v.put("sync_conflict", 1);
            for (String id : ids) db.update(table, v, idCol+"=?", new String[]{id});
            db.setTransactionSuccessful();
        } finally { db.endTransaction(); }
    }

    /** Clears flags so the next Upload retries these rows. Owner-scoped. */
    public void clearSyncConflicts(String ownerId) {
        SQLiteDatabase db = getWritableDatabase();
        db.execSQL("UPDATE "+T_NFC+" SET sync_conflict=0 WHERE sync_conflict=1 AND "+NFC_CID+
                " IN (SELECT "+CL_ID+" FROM "+T_CLS+" WHERE "+CL_OWNER+"=?)", new Object[]{ownerId});
        db.execSQL("UPDATE "+T_SESS+" SET sync_conflict=0 WHERE sync_conflict=1 AND "+SS_OWNER+"=?",
                new Object[]{ownerId});
        db.execSQL("UPDATE "+T_SCAN+" SET sync_conflict=0 WHERE sync_conflict=1 AND "+SL_SESS+
                " IN (SELECT "+SS_ID+" FROM "+T_SESS+" WHERE "+SS_OWNER+"=?)", new Object[]{ownerId});
    }

    /** Number of rows currently flagged as conflicts for this owner (cards, sessions, scan logs). */
    public int countSyncConflicts(String ownerId) {
        int n = 0;
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM "+T_NFC+" WHERE sync_conflict=1 AND "+
                NFC_CID+" IN (SELECT "+CL_ID+" FROM "+T_CLS+" WHERE "+CL_OWNER+"=?)", new String[]{ownerId});
        if (c.moveToFirst()) n += c.getInt(0); c.close();
        c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM "+T_SESS+" WHERE sync_conflict=1 AND "+SS_OWNER+"=?",
                new String[]{ownerId});
        if (c.moveToFirst()) n += c.getInt(0); c.close();
        c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM "+T_SCAN+" WHERE sync_conflict=1 AND "+SL_SESS+
                " IN (SELECT "+SS_ID+" FROM "+T_SESS+" WHERE "+SS_OWNER+"=?)", new String[]{ownerId});
        if (c.moveToFirst()) n += c.getInt(0); c.close();
        return n;
    }
}
