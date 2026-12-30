// ===============================
// FILE: RoleRouter.java
// PURPOSE: Single source of truth for "which dashboard does this logged-in
//          user land on" — used by both SplashActivity (returning users)
//          and LoginActivity (fresh sign-in) so the routing rule only
//          exists in one place.
//
// WHY THIS CALLS THE NETWORK EVEN THOUGH THE ROLE WAS ALREADY KNOWN AT
// SIGNUP: GoTrueSession.GoTrueUser.getRole() reads user_metadata, which is
// client-supplied at account-creation time and never updated after. The
// database row (public.profiles.role) is the actual source of truth an
// admin could change later (e.g. promoting a teacher to admin), and it's
// also the only thing available on a plain app relaunch via SplashActivity,
// where there is no fresh signup/login response to read metadata from at
// all. So this always asks the database — one small GET, guarded by RLS so
// it can only ever return the caller's own row — rather than trusting a
// locally cached or embedded claim about the user's role.
//
// OFFLINE BEHAVIOR: if this call fails (no network, e.g. SplashActivity on
// a plane), we fall back to routing into the teacher dashboard
// (MainActivity), which is the one dashboard whose data is fully cached
// locally in SQLite and works offline by design (see DatabaseHelper). This
// is not a security decision — offline routing here doesn't grant any
// data access, since every dashboard still enforces RLS as soon as it
// tries to hit the network — it's a UX decision to route to Somewhere
// Reasonable when a real determination isn't possible offline, rather than
// stranding the user on a spinner or bouncing them back to Login.
// ===============================
package com.Unicheck.attendance.tracker.utils;

import android.content.Context;
import android.content.Intent;

import com.Unicheck.attendance.tracker.activities.AdminDashboardActivity;
import com.Unicheck.attendance.tracker.activities.MainActivity;
import com.Unicheck.attendance.tracker.activities.StudentDashboardActivity;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.ProfileResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class RoleRouter {
    private RoleRouter() {}

    public interface RouteCallback {
        /** Called with the resolved Intent, already targeted at the correct dashboard — just startActivity() it. */
        void onRouted(Intent dashboardIntent);
    }

    /**
     * Resolves this device's logged-in user's role from public.profiles and
     * hands back an Intent for the right dashboard. Always calls back on
     * the caller — never silently does nothing — so callers can always
     * dismiss a progress dialog / proceed with navigation.
     */
    public static void routeToDashboard(Context context, RouteCallback callback) {
        SessionManager session = new SessionManager(context);

        if (!NetworkUtils.isConnected(context)) {
            callback.onRouted(new Intent(context, MainActivity.class));
            return;
        }

        ApiClient.getApi(context).getMyProfile().enqueue(new Callback<List<ProfileResponse>>() {
            @Override public void onResponse(Call<List<ProfileResponse>> call, Response<List<ProfileResponse>> resp) {
                if (!resp.isSuccessful() || resp.body() == null || resp.body().isEmpty()) {
                    // Profile row genuinely missing (shouldn't happen — the
                    // handle_new_user() trigger creates it at signup) or a
                    // transient server error. Falling back to the teacher
                    // dashboard is safer than crashing or stranding the user;
                    // RLS still governs everything it tries to load from there.
                    callback.onRouted(new Intent(context, MainActivity.class));
                    return;
                }
                ProfileResponse profile = resp.body().get(0);
                session.updateProfile(profile.getFullName(), profile.getRole(), profile.getStudentIdNumber());
                callback.onRouted(intentForRole(context, profile.getRole()));
            }
            @Override public void onFailure(Call<List<ProfileResponse>> call, Throwable t) {
                callback.onRouted(new Intent(context, MainActivity.class));
            }
        });
    }

    private static Intent intentForRole(Context context, String role) {
        if ("student".equals(role)) return new Intent(context, StudentDashboardActivity.class);
        if ("admin".equals(role))   return new Intent(context, AdminDashboardActivity.class);
        return new Intent(context, MainActivity.class); // "teacher" and any unrecognized value
    }
}
