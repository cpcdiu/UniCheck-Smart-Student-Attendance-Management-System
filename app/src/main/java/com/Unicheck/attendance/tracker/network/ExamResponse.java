package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/** Matches public.exams (see supabase/003_roles_and_academic_system.sql). */
public class ExamResponse {
    @SerializedName("id")         private String id;
    @SerializedName("course_id")  private String courseId;
    @SerializedName("teacher_id") private String teacherId;
    @SerializedName("exam_type")  private String examType; // quiz | midterm | final | test
    @SerializedName("exam_date")  private String examDate; // "YYYY-MM-DD"
    @SerializedName("start_time") private String startTime;
    @SerializedName("end_time")   private String endTime;
    @SerializedName("room")       private String room;
    @SerializedName("created_by") private String createdBy;

    public String getId()         { return id; }
    public String getCourseId()   { return courseId; }
    public String getTeacherId()  { return teacherId; }
    public String getExamType()   { return examType; }
    public String getExamDate()   { return examDate; }
    public String getStartTime()  { return startTime; }
    public String getEndTime()    { return endTime; }
    public String getRoom()       { return room; }
    public String getCreatedBy()  { return createdBy; }
}
