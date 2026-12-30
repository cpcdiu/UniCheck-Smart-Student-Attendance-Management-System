package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/**
 * Body for POST /rest/v1/exams. Room-double-booking on a given date is
 * enforced by exams_no_room_overlap (Postgres EXCLUDE constraint, see
 * supabase/003_roles_and_academic_system.sql) — not client-side.
 */
public class ExamRequest {
    @SerializedName("course_id")  private final String courseId;
    @SerializedName("teacher_id") private final String teacherId; // nullable
    @SerializedName("exam_type")  private final String examType;  // quiz | midterm | final | test
    @SerializedName("exam_date")  private final String examDate;  // "YYYY-MM-DD"
    @SerializedName("start_time") private final String startTime; // "HH:MM"
    @SerializedName("end_time")   private final String endTime;
    @SerializedName("room")       private final String room; // nullable
    @SerializedName("created_by") private final String createdBy;

    public ExamRequest(String courseId, String teacherId, String examType, String examDate,
                        String startTime, String endTime, String room, String createdBy) {
        this.courseId = courseId;
        this.teacherId = teacherId;
        this.examType = examType;
        this.examDate = examDate;
        this.startTime = startTime;
        this.endTime = endTime;
        this.room = room;
        this.createdBy = createdBy;
    }
}
