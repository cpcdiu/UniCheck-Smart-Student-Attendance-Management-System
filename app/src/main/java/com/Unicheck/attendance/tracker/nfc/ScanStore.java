package com.Unicheck.attendance.tracker.nfc;

/**
 * Persistence seam for attendance scanning. Extends NfcCardStore so card lookups
 * reuse the registration data. Implemented by DatabaseHelper.
 *
 * Note: implementations must not wrap these calls in runInTransaction together
 * with the existing attendance helpers, which close the database connection.
 */
public interface ScanStore extends NfcCardStore {

    /** @return the session, or null if no session has this id. */
    ScanSession findSession(String sessionId);

    boolean studentBelongsToClass(String studentId, String classId);

    /** @return "present", "absent", or null if no attendance row exists for that day. */
    String findAttendanceStatus(String studentId, String classId, String date);

    /** Writes present status via the existing attendance path (uploaded=0 for sync). */
    void markPresent(String studentId, String classId, String date, String ownerId, String nowDateTime);

    void appendScanLog(ScanLog log);
}
