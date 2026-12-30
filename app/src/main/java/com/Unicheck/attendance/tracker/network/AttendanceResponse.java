package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

public class AttendanceResponse {
    @SerializedName("student_id") private String studentId;
    @SerializedName("class_id")   private String classId;
    @SerializedName("date")       private String date;
    @SerializedName("status")     private String status;
    @SerializedName("owner_id")   private String ownerId;
    @SerializedName("created_at") private String createdAt;

    public String getStudentId() { return studentId; }
    public String getClassId() { return classId; }
    public String getDate() { return date; }
    public String getStatus() { return status; }
    public String getOwnerId() { return ownerId; }
    public String getCreatedAt() { return createdAt; }
}
