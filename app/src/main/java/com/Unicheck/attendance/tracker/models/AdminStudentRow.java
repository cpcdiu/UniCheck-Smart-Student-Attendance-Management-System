package com.Unicheck.attendance.tracker.models;

/** Client-side join of StudentResponse + that student's attendance counts, for AdminCourseDetailActivity. */
public class AdminStudentRow {
    public String studentRowId;
    public String studentName;
    public String studentIdNumber;
    public int present;
    public int total;
}
