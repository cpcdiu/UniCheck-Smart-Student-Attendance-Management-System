package com.Unicheck.attendance.tracker.models;

/**
 * A student enrolled in a class.
 *
 * id is a client-generated UUID — stable across devices, same as ClassModel.
 * studentIdNumber is the human-facing university ID (###-##-###), unique
 * within its class but NOT globally — two different classes can have a
 * student with the same number, by design.
 */
public class Student {
    private String id, classId;    // both UUIDs
    private String studentName, studentIdNumber, createdAt;
    private boolean uploaded;
    private String attendanceStatus = "present"; // transient, used only while marking

    public String getId()             { return id; }           public void setId(String v)              { id=v; }
    public String getStudentName() { return studentName; }  public void setStudentName(String v)  { studentName=v; }
    public String getStudentIdNumber(){return studentIdNumber;} public void setStudentIdNumber(String v){studentIdNumber=v;}
    public String getClassId()        { return classId; }      public void setClassId(String v)         { classId=v; }
    public String getCreatedAt()   { return createdAt; }    public void setCreatedAt(String v)    { createdAt=v; }
    public boolean isUploaded()    { return uploaded; }     public void setUploaded(boolean v)    { uploaded=v; }
    public String getAttendanceStatus(){return attendanceStatus;} public void setAttendanceStatus(String v){attendanceStatus=v;}
}
