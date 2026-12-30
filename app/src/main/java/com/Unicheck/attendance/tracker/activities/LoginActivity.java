// ===============================
// FILE: LoginActivity.java
// PURPOSE: Signs any UniCheck account (teacher, student, or admin) in using
//          Supabase Auth (GoTrue) via email + password, then routes to the
//          correct dashboard for that account's role (see RoleRouter).
//          Teacher accounts additionally get a full restore-from-cloud
//          pull first, so their dashboard is never empty after a fresh
//          login on this or any other device.
//
// IMPORTANT BEHAVIOR CHANGE FROM A PREVIOUS VERSION: this app can no longer
// log a user in for the FIRST time while offline. A previous version
// cached the teacher's plaintext password locally in SQLite specifically to
// allow that — but storing any password on-device, even for convenience, is
// exactly the kind of risk this migration exists to remove. Supabase Auth
// requires a live network round-trip to verify credentials, which is the
// same tradeoff Gmail, Instagram, and effectively every app with real
// server-side authentication makes. Once logged in, an ALREADY-ACTIVE
// session still works fully offline (see SessionManager) — only the very
// first sign-in on a given device needs connectivity.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.Toast;

import com.Unicheck.attendance.tracker.auth.AuthErrorParser;
import com.Unicheck.attendance.tracker.auth.GoTrueSession;
import com.Unicheck.attendance.tracker.auth.PasswordGrantRequest;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.sync.SyncManager;
import com.Unicheck.attendance.tracker.ui.ComposeHost;
import com.Unicheck.attendance.tracker.ui.screens.LoginComposeController;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.RoleRouter;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends BaseActivity {

    private SessionManager session;
    // Phase 3a Material 3 migration (docs/MIGRATION_PLAN.md): holds the
    // loading/error state LoginScreen (Compose) displays. See
    // LoginComposeController's doc comment — this plays exactly the role
    // the old etEmail/etPass View references played, just for the new UI.
    private LoginComposeController uiController;

    @Override
    protected boolean isStatusBarLight() {
        return false; // Dark indigo hero gradient needs light status bar icons
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        session = new SessionManager(this);
        uiController = new LoginComposeController();

        // Phase 3a: view layer is now Compose (ui/screens/LoginScreen.kt),
        // reached via the ComposeHost bridge. attemptLogin(email, password)
        // below is the exact same method LoginActivity always had — only
        // its two inputs now arrive as lambda parameters from the Compose
        // Sign In button instead of being read from EditText fields.
        ComposeHost.setLoginContent(
            this,
            uiController,
            this::attemptLogin,
            () -> startActivity(new Intent(this, ForgotPasswordActivity.class)),
            () -> startActivity(new Intent(this, RegisterActivity.class))
        );
    }

    private void attemptLogin(String rawEmail, String password) {
        String email = rawEmail == null ? "" : rawEmail.trim();

        if (TextUtils.isEmpty(email))    { uiController.setEmailError("Enter your email"); return; }
        if (TextUtils.isEmpty(password)) { uiController.setPasswordError("Enter your password"); return; }
        uiController.clearErrors();

        if (!NetworkUtils.isConnected(this)) {
            // No local password cache exists to fall back to — see class
            // header for why. This message is intentionally specific rather
            // than a generic "no internet" so it doesn't read as a bug.
            Toast.makeText(this,
                "You need an internet connection to sign in. Once signed in, the app works offline.",
                Toast.LENGTH_LONG).show();
            return;
        }

        uiController.setLoading(true);
        // "Restoring your classes…" (teacher-only, see restoreThenGo) is a
        // visibly longer, distinct phase the original UI called out by
        // name via ProgressDialog.setMessage(...). The Compose button
        // spinner only communicates "signing in" with no message slot, so
        // that one specific longer phase still uses a ProgressDialog,
        // shown only once sign-in has actually succeeded — not a
        // reintroduction of the dialog for the whole flow.
        ProgressDialog pd = new ProgressDialog(this);
        pd.setCancelable(false);

        ApiClient.getAuthApi().signIn("password",
                new PasswordGrantRequest(email, password))
            .enqueue(new Callback<GoTrueSession>() {
                @Override public void onResponse(Call<GoTrueSession> call, Response<GoTrueSession> resp) {
                    if (!resp.isSuccessful() || resp.body() == null || !resp.body().hasActiveSession()) {
                        uiController.setLoading(false);
                        Toast.makeText(LoginActivity.this, AuthErrorParser.parse(resp), Toast.LENGTH_LONG).show();
                        return;
                    }
                    session.saveSession(resp.body());
                    determineRoleThenProceed(pd);
                }
                @Override public void onFailure(Call<GoTrueSession> call, Throwable t) {
                    uiController.setLoading(false);
                    String msg = "Network error: " + t.getMessage();
                    if (t.getMessage() != null && t.getMessage().contains("Unable to resolve host")) {
                        msg += " (Check your internet or Supabase URL)";
                    }
                    Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                }
            });
    }

    /**
     * Role must be known BEFORE deciding whether to run fullRestoreFromCloud
     * — that restore rebuilds the TEACHER-specific local SQLite cache
     * (DatabaseHelper's owner-scoped classes/students/attendance tables),
     * which is meaningless (and, worse, would pull a student's own
     * newly-RLS-visible enrolled classes into a cache keyed as if the
     * student owned them) for a student or admin account. Only teachers
     * get the local-cache restore; students and admins read live from
     * Supabase on their own dashboards instead.
     */
    private void determineRoleThenProceed(ProgressDialog pd) {
        // uiController stays in its "loading" (spinner-on-button) state
        // through role lookup — this step is normally fast and didn't get
        // its own distinct message in the original UI either.
        RoleRouter.routeToDashboard(this, dashboardIntent -> {
            boolean isTeacher = dashboardIntent.getComponent() != null
                && MainActivity.class.getName().equals(dashboardIntent.getComponent().getClassName());
            if (isTeacher) {
                restoreThenGo(pd, dashboardIntent);
            } else {
                uiController.setLoading(false);
                startActivity(dashboardIntent);
                finish();
            }
        });
    }

    private void restoreThenGo(ProgressDialog pd, Intent dashboardIntent) {
        // Only now — teacher confirmed, restore about to start — does the
        // original "Restoring your classes…" message actually need to be
        // shown, so the dialog appears here rather than at sign-in start.
        pd.setMessage("Restoring your classes…");
        pd.show();
        // Pull every class/student/attendance row this teacher owns down
        // from Supabase BEFORE showing the dashboard — this is what makes
        // data reappear on a fresh login or new device. Row Level Security
        // guarantees this only ever returns rows this teacher actually owns.
        new SyncManager(this).fullRestoreFromCloud(session.getUserId(), new SyncManager.RestoreCallback() {
            @Override public void onSuccess(int classes, int students, int attendance) {
                pd.dismiss();
                uiController.setLoading(false);
                runOnUiThread(() -> { startActivity(dashboardIntent); finish(); });
            }
            @Override public void onFailure(String msg) {
                pd.dismiss();
                uiController.setLoading(false);
                // Restore failing shouldn't block login — whatever's cached
                // locally is still shown. Just let the teacher know so it's
                // not a silent surprise if something looks incomplete.
                runOnUiThread(() -> {
                    Toast.makeText(LoginActivity.this, msg, Toast.LENGTH_LONG).show();
                    startActivity(dashboardIntent);
                    finish();
                });
            }
        });
    }
}
