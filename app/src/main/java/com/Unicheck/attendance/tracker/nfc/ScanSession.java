package com.Unicheck.attendance.tracker.nfc;

/** One attendance session for a class on a date. Plain data, no Android types. */
public final class ScanSession {
    public final String id;
    public final String classId;
    public final String ownerId;
    public final String date;      // yyyy-MM-dd, same format as attendance.date
    public final boolean open;

    public ScanSession(String id, String classId, String ownerId, String date, boolean open) {
        this.id = id;
        this.classId = classId;
        this.ownerId = ownerId;
        this.date = date;
        this.open = open;
    }
}
