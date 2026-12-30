package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

public class StudentRequest {
    @SerializedName("id")               private String id;
    @SerializedName("student_name")     private String studentName;
    @SerializedName("student_id_number")private String studentIdNumber;
    @SerializedName("class_id")         private String classId;
    @SerializedName("created_at")       private String createdAt;

    public StudentRequest(String id, String studentName, String studentIdNumber, String classId, String createdAt) {
        this.id = id; this.studentName = studentName; this.studentIdNumber = studentIdNumber;
        this.classId = classId; this.createdAt = createdAt;
    }
    public String getId() { return id; }
    public String getStudentName() { return studentName; }
    public String getStudentIdNumber() { return studentIdNumber; }
    public String getClassId() { return classId; }
    public String getCreatedAt() { return createdAt; }
}
