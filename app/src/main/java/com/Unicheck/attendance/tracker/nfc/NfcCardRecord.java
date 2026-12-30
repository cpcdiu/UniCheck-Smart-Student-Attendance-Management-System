package com.Unicheck.attendance.tracker.nfc;

/** Plain data holder for one card registration. No Android types. */
public final class NfcCardRecord {
    public final String id;
    public final String studentId;
    public final String classId;
    public final String cardIdentifier;
    public final String cardType;
    public final String registeredAt;

    public NfcCardRecord(String id, String studentId, String classId,
                         String cardIdentifier, String cardType, String registeredAt) {
        this.id = id;
        this.studentId = studentId;
        this.classId = classId;
        this.cardIdentifier = cardIdentifier;
        this.cardType = cardType;
        this.registeredAt = registeredAt;
    }
}
