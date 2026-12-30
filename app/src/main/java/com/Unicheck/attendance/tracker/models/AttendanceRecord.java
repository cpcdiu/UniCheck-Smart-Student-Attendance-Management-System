package com.Unicheck.attendance.tracker.models;

/**
 * studentId / classId are UUIDs (matching Student.id / ClassModel.id).
 * ownerId is the Supabase Auth user id (auth.uid()) of the teacher who
 * owns this record — enforced server-side by Row Level Security (see
 * supabase/001_schema.sql, attendance_*_own policies), never trusted from
 * the client alone.
 */
public class AttendanceRecord {
    private int id; // local SQLite row id only — never sent to Supabase
    private String studentId, classId, date, status, createdAt, ownerId;
    private boolean uploaded;
    public int getId()           { return id; }       public void setId(int v)          { id=v; }
    public String getStudentId() { return studentId; } public void setStudentId(String v){ studentId=v; }
    public String getClassId()   { return classId; }   public void setClassId(String v)  { classId=v; }
    public String getDate()      { return date; }      public void setDate(String v)     { date=v; }
    public String getStatus()    { return status; }    public void setStatus(String v)   { status=v; }
    public boolean isUploaded()  { return uploaded; }  public void setUploaded(boolean v){ uploaded=v; }
    public String getCreatedAt() { return createdAt; } public void setCreatedAt(String v){ createdAt=v; }
    public String getOwnerId()   { return ownerId; }   public void setOwnerId(String v)  { ownerId=v; }
}
