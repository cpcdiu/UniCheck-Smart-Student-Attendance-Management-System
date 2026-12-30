package com.Unicheck.attendance.tracker.models;
/** Holds a student's attendance status for a specific day (used in history view). */
public class StudentDayStatus {
    private String studentId;
    private String studentName, studentIdNumber, status;
    public String getStudentId()     { return studentId; }     public void setStudentId(String v)       { studentId=v; }
    public String getStudentName()   { return studentName; }   public void setStudentName(String v)     { studentName=v; }
    public String getStudentIdNumber(){ return studentIdNumber;} public void setStudentIdNumber(String v){ studentIdNumber=v; }
    public String getStatus()        { return status; }        public void setStatus(String v)          { status=v; }
}
