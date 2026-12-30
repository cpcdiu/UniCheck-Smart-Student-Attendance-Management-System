package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

public class ClassResponse {
    @SerializedName("id")         private String id;
    @SerializedName("class_name") private String className;
    @SerializedName("section")    private String section;
    @SerializedName("owner_id")   private String ownerId;
    @SerializedName("created_at") private String createdAt;

    public String getId() { return id; }
    public String getClassName() { return className; }
    public String getSection() { return section; }
    public String getOwnerId() { return ownerId; }
    public String getCreatedAt() { return createdAt; }
}
