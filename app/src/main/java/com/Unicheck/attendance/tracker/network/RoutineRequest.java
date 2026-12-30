package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/**
 * Body for POST /rest/v1/routines. Uniqueness/conflict enforcement is NOT
 * done here — see routines_no_teacher_overlap / routines_no_room_overlap
 * (supabase/003_roles_and_academic_system.sql), Postgres EXCLUDE
 * constraints that reject a conflicting insert at the database level. A
 * 409/23P01 response here means a real conflict, not a client bug.
 */
public class RoutineRequest {
    @SerializedName("course_id")   private final String courseId;
    @SerializedName("teacher_id")  private final String teacherId;
    @SerializedName("day_of_week") private final int dayOfWeek;
    @SerializedName("start_time")  private final String startTime; // "HH:MM"
    @SerializedName("end_time")    private final String endTime;
    @SerializedName("room")        private final String room; // nullable
    @SerializedName("created_by")  private final String createdBy;

    public RoutineRequest(String courseId, String teacherId, int dayOfWeek, String startTime, String endTime, String room, String createdBy) {
        this.courseId = courseId;
        this.teacherId = teacherId;
        this.dayOfWeek = dayOfWeek;
        this.startTime = startTime;
        this.endTime = endTime;
        this.room = room;
        this.createdBy = createdBy;
    }
}
