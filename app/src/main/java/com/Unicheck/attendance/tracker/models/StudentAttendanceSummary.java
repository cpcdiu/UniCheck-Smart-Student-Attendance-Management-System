package com.Unicheck.attendance.tracker.models;
public class StudentAttendanceSummary {
    private String studentId;
    private int totalDays, presentDays;
    private String studentName, rollNumber;
    private float percentage;
    public String getStudentId()  { return studentId; }  public void setStudentId(String v)    { studentId=v; }
    public String getStudentName(){ return studentName; } public void setStudentName(String v)  { studentName=v; }
    public String getRollNumber() { return rollNumber; }  public void setRollNumber(String v)   { rollNumber=v; }
    public int getTotalDays()     { return totalDays; }   public void setTotalDays(int v)       { totalDays=v; }
    public int getPresentDays()   { return presentDays; } public void setPresentDays(int v)     { presentDays=v; }
    public float getPercentage()  { return percentage; }  public void setPercentage(float v)    { percentage=v; }
}
