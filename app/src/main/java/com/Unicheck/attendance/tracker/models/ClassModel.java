package com.Unicheck.attendance.tracker.models;

/**
 * A class/course taught by a teacher.
 *
 * id is a client-generated UUID (not a local SQLite autoincrement int) so it
 * stays stable across devices, reinstalls, and re-logins — this is the same
 * id used both locally and in Supabase, which is what makes cross-device
 * sync possible at all.
 *
 * ownerId is the Supabase Auth user id (a UUID, same as auth.uid()) of the
 * teacher who owns this class. This is what Postgres Row Level Security
 * checks against on every insert/select/update/delete (see
 * supabase/001_schema.sql, classes_*_own policies) — it is never a
 * self-chosen username, and the app never needs to send it as a query
 * filter, since RLS applies it automatically based on the caller's own
 * verified session.
 */
public class ClassModel {
    private String id;             // UUID
    private String className, section, createdAt;
    private String ownerId;        // Supabase auth.uid() of the owning teacher
    private boolean uploaded;      // synced to Supabase?

    public String getId() { return id; }                     public void setId(String v) { id=v; }
    public String getClassName() { return className; }       public void setClassName(String v) { className=v; }
    public String getSection()   { return section; }         public void setSection(String v)   { section=v; }
    public String getOwnerId()   { return ownerId; }          public void setOwnerId(String v)   { ownerId=v; }
    public String getCreatedAt() { return createdAt; }       public void setCreatedAt(String v) { createdAt=v; }
    public boolean isUploaded()  { return uploaded; }         public void setUploaded(boolean v) { uploaded=v; }
    public String getDisplayName() {
        return (section!=null&&!section.isEmpty()) ? className+" — "+section : className;
    }
}
