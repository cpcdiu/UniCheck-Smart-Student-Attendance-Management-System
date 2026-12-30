package com.Unicheck.attendance.tracker.network;

import com.google.gson.annotations.SerializedName;

/** Upload row for public.attendance_sessions (migration 008). */
public class AttendanceSessionRequest {
    @SerializedName("id")           private String id;
    @SerializedName("class_id")     private String classId;
    @SerializedName("owner_id")     private String ownerId;
    @SerializedName("session_date") private String sessionDate;
    @SerializedName("status")       private String status;
    @SerializedName("created_at")   private String createdAt;
    @SerializedName("closed_at")    private String closedAt;

    public AttendanceSessionRequest(String id, String classId, String ownerId, String sessionDate,
                                    String status, String createdAt, String closedAt) {
        this.id = id; this.classId = classId; this.ownerId = ownerId; this.sessionDate = sessionDate;
        this.status = status; this.createdAt = createdAt; this.closedAt = closedAt;
    }
    public String getId() { return id; }
    public String getStatus() { return status; }
}
