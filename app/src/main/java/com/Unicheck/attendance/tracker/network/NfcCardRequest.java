package com.Unicheck.attendance.tracker.network;

import com.google.gson.annotations.SerializedName;

/** Upload row for public.student_nfc_cards (migration 007). Field names match columns. */
public class NfcCardRequest {
    @SerializedName("id")              private String id;
    @SerializedName("student_id")      private String studentId;
    @SerializedName("class_id")        private String classId;
    @SerializedName("owner_id")        private String ownerId;
    @SerializedName("card_identifier") private String cardIdentifier;
    @SerializedName("card_type")       private String cardType;
    @SerializedName("is_active")       private boolean active;
    @SerializedName("registered_at")   private String registeredAt;
    @SerializedName("deactivated_at")  private String deactivatedAt;

    public NfcCardRequest(String id, String studentId, String classId, String ownerId,
                          String cardIdentifier, String cardType, boolean active,
                          String registeredAt, String deactivatedAt) {
        this.id = id; this.studentId = studentId; this.classId = classId; this.ownerId = ownerId;
        this.cardIdentifier = cardIdentifier; this.cardType = cardType; this.active = active;
        this.registeredAt = registeredAt; this.deactivatedAt = deactivatedAt;
    }
    public String getId() { return id; }
    public boolean isActive() { return active; }
}
