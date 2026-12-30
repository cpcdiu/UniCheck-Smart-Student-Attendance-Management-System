// ===============================
// FILE: SplashActivity.java
// PURPOSE: Decides whether to route to Login or the correct role-based
//          dashboard (see RoleRouter), based on REAL session validity, not
//          just a boolean "was logged in once" flag.
//
// Three cases:
//   1. Access token still valid (not expired) -> straight to dashboard.
//   2. Access token expired but a refresh token exists -> attempt a silent
//      refresh; on success, go to dashboard with a brand-new access token;
//      on failure (refresh token itself expired/revoked), fall through to
//      Login.
//   3. No session at all -> Login.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import com.Unicheck.attendance.tracker.auth.GoTrueSession;
import com.Unicheck.attendance.tracker.auth.RefreshGrantRequest;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.RoleRouter;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class SplashActivity extends BaseActivity {

    private static final long MIN_SPLASH_MS = 900L; // brief, deliberate branding pause

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        // Phase 3 Material 3 migration (docs/MIGRATION_PLAN.md): this
        // screen's UI is now Compose (ui/screens/SplashScreen.kt), reached
        // via the small Java-callable bridge in ui/ComposeHost.kt. Nothing
        // below this line changed — session/refresh/routing logic is
        // byte-for-byte the same as before the migration.
        com.Unicheck.attendance.tracker.ui.ComposeHost.setSplashContent(this);

        SessionManager session = new SessionManager(this);
        long start = System.currentTimeMillis();

        if (session.hasUnexpiredAccessToken()) {
            routeAfterMinDelay(start, true);
            return;
        }

        if (session.hasRefreshToken()) {
            if (NetworkUtils.isConnected(this)) {
                // Access token expired, but we might still have a valid refresh
                // token — try to silently get a new access token rather than
                // forcing the teacher to type their password in again.
                ApiClient.getAuthApi().refreshSession(
                        "refresh_token",
                        new RefreshGrantRequest(session.getRefreshToken()))
                    .enqueue(new Callback<GoTrueSession>() {
                        @Override public void onResponse(Call<GoTrueSession> call, Response<GoTrueSession> resp) {
                            boolean refreshed = resp.isSuccessful() && resp.body() != null && resp.body().hasActiveSession();
                            if (refreshed) session.updateTokens(resp.body());
                            else session.logout(); // refresh token itself is dead — require a real login
                            routeAfterMinDelay(start, refreshed);
                        }
                        @Override public void onFailure(Call<GoTrueSession> call, Throwable t) {
                            // Network hiccup during refresh: don't destroy the
                            // session over a transient failure — just send them
                            // to Login this one time; a later successful login
                            // (or a future launch with connectivity) recovers.
                            routeAfterMinDelay(start, false);
                        }
                    });
            } else {
                // Offline, but we have a refresh token — meaning they're still
                // logged in, we just can't refresh right now. Let them in
                // to use the local DB; they'll sync when back online.
                routeAfterMinDelay(start, true);
            }
            return;
        }

        // No token at all.
        routeAfterMinDelay(start, false);
    }

    private void routeAfterMinDelay(long startTime, boolean goToDashboard) {
        long elapsed = System.currentTimeMillis() - startTime;
        long remaining = Math.max(0, MIN_SPLASH_MS - elapsed);
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (!goToDashboard) {
                startActivity(new Intent(this, LoginActivity.class));
                finish();
                return;
            }
            // Role-aware routing (see RoleRouter) — falls back to the
            // teacher dashboard if offline or the profile fetch fails,
            // which is safe since every dashboard still enforces RLS on
            // its own data as soon as it hits the network.
            RoleRouter.routeToDashboard(this, dashboardIntent -> {
                startActivity(dashboardIntent);
                finish();
            });
        }, remaining);
    }
}
