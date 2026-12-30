package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/** Matches public.routines (see supabase/003_roles_and_academic_system.sql). */
public class RoutineResponse {
    @SerializedName("id")          private String id;
    @SerializedName("course_id")   private String courseId;
    @SerializedName("teacher_id")  private String teacherId;
    @SerializedName("day_of_week") private int dayOfWeek; // 0=Sunday .. 6=Saturday
    @SerializedName("start_time")  private String startTime; // "HH:MM:SS"
    @SerializedName("end_time")    private String endTime;
    @SerializedName("room")        private String room;
    @SerializedName("created_by")  private String createdBy;

    public String getId()         { return id; }
    public String getCourseId()   { return courseId; }
    public String getTeacherId()  { return teacherId; }
    public int getDayOfWeek()     { return dayOfWeek; }
    public String getStartTime()  { return startTime; }
    public String getEndTime()    { return endTime; }
    public String getRoom()       { return room; }
    public String getCreatedBy()  { return createdBy; }
}
