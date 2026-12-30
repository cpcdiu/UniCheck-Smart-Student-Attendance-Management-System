package com.Unicheck.attendance.tracker.network;

import com.google.gson.annotations.SerializedName;

/** Upload row for public.nfc_scan_logs (migration 008). Append-only in the cloud. */
public class NfcScanLogRequest {
    @SerializedName("id")                 private String id;
    @SerializedName("session_id")         private String sessionId;
    @SerializedName("student_id")         private String studentId;   // null for unknown cards
    @SerializedName("card_identifier")    private String cardIdentifier;
    @SerializedName("scanned_at")         private String scannedAt;
    @SerializedName("scan_status")        private String scanStatus;
    @SerializedName("device_identifier")  private String deviceIdentifier;

    public NfcScanLogRequest(String id, String sessionId, String studentId, String cardIdentifier,
                             String scannedAt, String scanStatus, String deviceIdentifier) {
        this.id = id; this.sessionId = sessionId; this.studentId = studentId;
        this.cardIdentifier = cardIdentifier; this.scannedAt = scannedAt;
        this.scanStatus = scanStatus; this.deviceIdentifier = deviceIdentifier;
    }
    public String getId() { return id; }
}
