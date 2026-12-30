package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/**
 * Matches public.system_config (see
 * supabase/003_roles_and_academic_system.sql) — a single-row table holding
 * admin-tunable attendance-status thresholds and the Study Materials URL,
 * so these aren't hardcoded across multiple screens. Every logged-in role
 * can read this (RLS: select using (true)); only admins can update it.
 */
public class SystemConfigResponse {
    @SerializedName("good_threshold")      private double goodThreshold;
    @SerializedName("warning_threshold")   private double warningThreshold;
    @SerializedName("critical_threshold")  private double criticalThreshold;
    @SerializedName("study_materials_url") private String studyMaterialsUrl;

    public double getGoodThreshold()      { return goodThreshold; }
    public double getWarningThreshold()   { return warningThreshold; }
    public double getCriticalThreshold()  { return criticalThreshold; }
    public String getStudyMaterialsUrl()  { return studyMaterialsUrl; }
}
