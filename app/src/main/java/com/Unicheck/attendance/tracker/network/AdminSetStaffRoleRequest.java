package com.Unicheck.attendance.tracker.network;
import com.google.gson.annotations.SerializedName;

/**
 * Body for POST /rest/v1/rpc/admin_set_staff_role — field names must
 * exactly match the SQL function's parameter names (see
 * supabase/003_roles_and_academic_system.sql), which is how PostgREST
 * maps a JSON body onto a Postgres function call.
 */
public class AdminSetStaffRoleRequest {
    @SerializedName("target_user_id") private final String targetUserId;
    @SerializedName("new_role")       private final String newRole;

    public AdminSetStaffRoleRequest(String targetUserId, String newRole) {
        this.targetUserId = targetUserId;
        this.newRole = newRole;
    }
}
