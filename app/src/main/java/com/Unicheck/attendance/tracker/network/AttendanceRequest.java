package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

public class AttendanceRequest {
    @SerializedName("student_id") private String studentId;
    @SerializedName("class_id")   private String classId;
    @SerializedName("date")       private String date;
    @SerializedName("status")     private String status;
    @SerializedName("owner_id")   private String ownerId;
    @SerializedName("created_at") private String createdAt;

    public AttendanceRequest(String studentId, String classId, String date, String status, String ownerId, String createdAt) {
        this.studentId = studentId;
        this.classId = classId;
        this.date = date;
        this.status = status;
        this.ownerId = ownerId;
        this.createdAt = createdAt;
    }

    public String getStudentId() { return studentId; }
    public void setStudentId(String v) { studentId = v; }
    public String getClassId() { return classId; }
    public void setClassId(String v) { classId = v; }
    public String getDate() { return date; }
    public void setDate(String v) { date = v; }
    public String getStatus() { return status; }
    public void setStatus(String v) { status = v; }
    public String getOwnerId() { return ownerId; }
    public void setOwnerId(String v) { ownerId = v; }
    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String v) { createdAt = v; }
}
