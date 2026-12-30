package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/**
 * owner_id is a UUID matching auth.uid() of the user creating this row —
 * NOT a username. RLS's classes_insert_own policy rejects any insert where
 * owner_id doesn't equal the caller's own auth.uid(), so a spoofed value
 * here would simply fail server-side rather than succeed with wrong data.
 */
public class ClassRequest {
    @SerializedName("id")         private String id;
    @SerializedName("class_name") private String className;
    @SerializedName("section")    private String section;
    @SerializedName("owner_id")   private String ownerId;
    @SerializedName("created_at") private String createdAt;

    public ClassRequest(String id, String className, String section, String ownerId, String createdAt) {
        this.id = id; this.className = className; this.section = section;
        this.ownerId = ownerId; this.createdAt = createdAt;
    }
    public String getId() { return id; }
    public String getClassName() { return className; }
    public String getSection() { return section; }
    public String getOwnerId() { return ownerId; }
    public String getCreatedAt() { return createdAt; }
}
