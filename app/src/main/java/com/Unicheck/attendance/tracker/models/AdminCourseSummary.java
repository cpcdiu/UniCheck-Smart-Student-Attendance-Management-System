package com.Unicheck.attendance.tracker.models;

/**
 * Client-side aggregate, computed by joining ClassResponse + StudentResponse
 * + AttendanceResponse for admin drill-down screens (Teacher Management ->
 * a teacher's courses). Not a database table or view — just a plain holder
 * for numbers already fetched and computed in AdminTeacherCoursesActivity.
 */
public class AdminCourseSummary {
    public String courseId;
    public String courseName;
    public String section;
    public int studentCount;
    public int totalAttendanceRecords;   // present + absent records logged, across all students in this course
    public int presentAttendanceRecords;
    public double averageAttendancePercent; // 0 when totalAttendanceRecords == 0 — see AttendanceCalculator.percentage
}
