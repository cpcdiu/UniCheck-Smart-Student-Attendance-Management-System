package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

public class StudentResponse {
    @SerializedName("id")               private String id;
    @SerializedName("student_name")     private String studentName;
    @SerializedName("student_id_number")private String studentIdNumber;
    @SerializedName("class_id")         private String classId;
    @SerializedName("created_at")       private String createdAt;

    public String getId() { return id; }
    public String getStudentName() { return studentName; }
    public String getStudentIdNumber() { return studentIdNumber; }
    public String getClassId() { return classId; }
    public String getCreatedAt() { return createdAt; }
}
