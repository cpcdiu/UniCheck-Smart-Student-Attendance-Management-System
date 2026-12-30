package com.Unicheck.attendance.tracker.nfc;

import java.util.UUID;

/**
 * Attendance scan rules. Android-free, so it is unit tested on the JVM.
 *
 * Rules, checked in this order:
 *  1. No session with that id                  -> SESSION_NOT_FOUND (nothing written)
 *  2. Session belongs to another teacher       -> NOT_YOUR_SESSION  (nothing written)
 *  3. Empty card id                            -> INVALID_CARD      (nothing written)
 *  4. Session closed                           -> SESSION_CLOSED    (logged)
 *  5. Card not registered to an active student -> UNKNOWN_CARD      (logged)
 *  6. Student not enrolled in this class       -> STUDENT_NOT_IN_CLASS (logged)
 *  7. Already marked present for the date      -> ALREADY_RECORDED  (logged, no write)
 *  8. Otherwise                                -> RECORDED          (present written, logged)
 *
 * SECURITY: a scan proves only that a card with this UID was presented. It is
 * not proof of identity (see UidCardAuthenticator). Scans are recorded for audit
 * and attendance, not as authentication.
 */
public final class ScanProcessor {

    public enum Outcome {
        RECORDED, ALREADY_RECORDED, UNKNOWN_CARD, STUDENT_NOT_IN_CLASS,
        SESSION_CLOSED, SESSION_NOT_FOUND, NOT_YOUR_SESSION, INVALID_CARD
    }

    public static final class Result {
        public final Outcome outcome;
        public final String studentId; // null when no student was identified
        Result(Outcome outcome, String studentId) {
            this.outcome = outcome;
            this.studentId = studentId;
        }
    }

    private final ScanStore store;

    public ScanProcessor(ScanStore store) {
        this.store = store;
    }

    /**
     * @param nowDateTime    local timestamp in the app's attendance format
     * @param deviceId       identifier of this device, stored on the scan log
     */
    public Result process(String sessionId, String teacherId, String cardIdentifier,
                          String deviceId, String nowDateTime) {
        ScanSession session = sessionId == null ? null : store.findSession(sessionId);
        if (session == null) return new Result(Outcome.SESSION_NOT_FOUND, null);
        if (teacherId == null || !teacherId.equals(session.ownerId)) {
            return new Result(Outcome.NOT_YOUR_SESSION, null);
        }
        if (cardIdentifier == null || cardIdentifier.isEmpty()) {
            return new Result(Outcome.INVALID_CARD, null);
        }
        if (!session.open) {
            log(session, null, cardIdentifier, deviceId, nowDateTime, Outcome.SESSION_CLOSED);
            return new Result(Outcome.SESSION_CLOSED, null);
        }

        String studentId = store.findActiveCardOwner(cardIdentifier);
        if (studentId == null) {
            log(session, null, cardIdentifier, deviceId, nowDateTime, Outcome.UNKNOWN_CARD);
            return new Result(Outcome.UNKNOWN_CARD, null);
        }
        if (!store.studentBelongsToClass(studentId, session.classId)) {
            log(session, studentId, cardIdentifier, deviceId, nowDateTime, Outcome.STUDENT_NOT_IN_CLASS);
            return new Result(Outcome.STUDENT_NOT_IN_CLASS, studentId);
        }
        if ("present".equals(store.findAttendanceStatus(studentId, session.classId, session.date))) {
            log(session, studentId, cardIdentifier, deviceId, nowDateTime, Outcome.ALREADY_RECORDED);
            return new Result(Outcome.ALREADY_RECORDED, studentId);
        }

        store.markPresent(studentId, session.classId, session.date, session.ownerId, nowDateTime);
        log(session, studentId, cardIdentifier, deviceId, nowDateTime, Outcome.RECORDED);
        return new Result(Outcome.RECORDED, studentId);
    }

    private void log(ScanSession session, String studentId, String cardId,
                     String deviceId, String when, Outcome outcome) {
        store.appendScanLog(new ScanLog(UUID.randomUUID().toString(), session.id, studentId,
                cardId, when, outcome.name(), deviceId));
    }
}
