package com.Unicheck.attendance.tracker.nfc;

/**
 * One audit entry per card tap that reached a session. Every outcome is logged,
 * including rejected ones, except taps that cannot be attributed to a valid
 * session owned by the signed-in teacher (those are not written anywhere).
 */
public final class ScanLog {
    public final String id;
    public final String sessionId;
    public final String studentId;        // null when the card is unknown
    public final String cardIdentifier;
    public final String scannedAt;
    public final String scanStatus;       // ScanProcessor.Outcome name
    public final String deviceIdentifier;

    public ScanLog(String id, String sessionId, String studentId, String cardIdentifier,
                   String scannedAt, String scanStatus, String deviceIdentifier) {
        this.id = id;
        this.sessionId = sessionId;
        this.studentId = studentId;
        this.cardIdentifier = cardIdentifier;
        this.scannedAt = scannedAt;
        this.scanStatus = scanStatus;
        this.deviceIdentifier = deviceIdentifier;
    }
}
