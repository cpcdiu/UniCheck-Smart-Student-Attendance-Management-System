package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/**
 * Matches public.enrollments — a VIEW (see
 * supabase/003_roles_and_academic_system.sql), not a real table. A row
 * exists here the moment a teacher has added this student's ID to a
 * course roster, whether or not that student has registered an account
 * yet. When queried by a logged-in student, RLS on the underlying
 * students/classes/profiles tables restricts this to only that student's
 * own rows (matched via student_id_number), so no extra filter is needed
 * client-side.
 */
public class EnrollmentResponse {
    @SerializedName("student_row_id")     private String studentRowId;
    @SerializedName("course_id")          private String courseId;
    @SerializedName("student_user_id")    private String studentUserId; // null until that student registers
    @SerializedName("roster_name")        private String rosterName;
    @SerializedName("student_id_number")  private String studentIdNumber;
    @SerializedName("teacher_id")         private String teacherId;
    @SerializedName("course_name")        private String courseName;
    @SerializedName("course_section")     private String courseSection;

    public String getStudentRowId()    { return studentRowId; }
    public String getCourseId()        { return courseId; }
    public String getStudentUserId()   { return studentUserId; }
    public String getRosterName()      { return rosterName; }
    public String getStudentIdNumber() { return studentIdNumber; }
    public String getTeacherId()       { return teacherId; }
    public String getCourseName()      { return courseName; }
    public String getCourseSection()   { return courseSection; }
}
