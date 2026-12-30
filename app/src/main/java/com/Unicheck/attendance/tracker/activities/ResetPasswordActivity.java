// ===============================
// FILE: ResetPasswordActivity.java
// PURPOSE: Step 2 of the "Forgot Password" flow — receives the deep link
//          Supabase Auth (GoTrue) put in the reset email, extracts the
//          short-lived recovery access token GoTrue attached to it, and
//          lets the teacher set a new password with that token.
//
// HOW THE LINK ARRIVES: GoTrue redirects the browser to
//   unicheck://reset-password#access_token=...&refresh_token=...&type=recovery&expires_in=...
// exactly matching the redirect_to value ForgotPasswordActivity passed to
// /auth/v1/recover. Note this is a URL FRAGMENT (after '#'), not query
// parameters — GoTrue puts the token there specifically so it is never sent
// to any web server as part of a request (fragments are client-side only).
// Android's Intent.getData().getFragment() reads it the same way.
//
// The manifest intent-filter for this activity (see AndroidManifest.xml)
// registers "unicheck" as a custom scheme so Android routes that link
// straight into this activity instead of a browser.
//
// SECURITY: the recovery access token is used ONLY for the single
// PUT /auth/v1/user call below and is never written to SessionManager,
// logged, or reused for anything else. It is a distinct, single-purpose,
// short-lived credential — not a normal login session — precisely so that
// clicking a reset link can never silently log the teacher into someone
// else's session or leave a stray authenticated session lying around.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.auth.AuthErrorParser;
import com.Unicheck.attendance.tracker.auth.GoTrueSession;
import com.Unicheck.attendance.tracker.auth.UpdatePasswordRequest;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import java.util.HashMap;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ResetPasswordActivity extends BaseActivity {

    private TextView tvStatus;
    private TextInputLayout tilNewPassword, tilConfirmPassword;
    private TextInputEditText etNewPassword, etConfirmPassword;
    private MaterialButton btnSetPassword;

    /** The short-lived recovery access token pulled from the deep link's fragment. Null if absent/invalid. */
    private String recoveryAccessToken;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_reset_password);
        setupInsets(findViewById(android.R.id.content));

        tvStatus            = findViewById(R.id.tvStatus);
        tilNewPassword       = findViewById(R.id.tilNewPassword);
        tilConfirmPassword   = findViewById(R.id.tilConfirmPassword);
        etNewPassword        = findViewById(R.id.etNewPassword);
        etConfirmPassword    = findViewById(R.id.etConfirmPassword);
        btnSetPassword       = findViewById(R.id.btnSetPassword);

        btnSetPassword.setOnClickListener(v -> attemptSetNewPassword());

        parseRecoveryLink(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        parseRecoveryLink(intent);
    }

    /**
     * Reads the "type=recovery" + "access_token=..." pair out of the deep
     * link's fragment. Handles three distinct failure shapes gracefully:
     *   1. No data/fragment at all (activity opened some other way)
     *   2. A fragment present but missing/blank access_token (malformed or
     *      already-consumed link)
     *   3. type != "recovery" (a different kind of GoTrue link opened here
     *      by mistake, e.g. an email-confirmation link)
     * GoTrue itself is what actually enforces expiry — an expired link's
     * access_token will simply be rejected with 401 by updatePassword()
     * below, which is handled separately as "link expired."
     */
    private void parseRecoveryLink(Intent intent) {
        Uri data = intent != null ? intent.getData() : null;
        String fragment = data != null ? data.getFragment() : null;

        if (TextUtils.isEmpty(fragment)) {
            showInvalidLinkState("This reset link looks incomplete. Please request a new one from the sign-in screen.");
            return;
        }

        Map<String, String> params = parseFragmentParams(fragment);
        String type = params.get("type");
        String token = params.get("access_token");
        String errorCode = params.get("error_code");
        String errorDescription = params.get("error_description");

        if (!TextUtils.isEmpty(errorCode) || !TextUtils.isEmpty(errorDescription)) {
            // GoTrue itself redirects with error params in the fragment when
            // the link has already expired or was already used once.
            String friendly = !TextUtils.isEmpty(errorDescription)
                    ? errorDescription.replace('+', ' ')
                    : "This reset link is no longer valid.";
            showInvalidLinkState(friendly + " Please request a new password reset link.");
            return;
        }

        if (TextUtils.isEmpty(token) || !"recovery".equals(type)) {
            showInvalidLinkState("This reset link is invalid or has already been used. Please request a new one.");
            return;
        }

        recoveryAccessToken = token;
        showReadyState();
    }

    private Map<String, String> parseFragmentParams(String fragment) {
        Map<String, String> map = new HashMap<>();
        for (String pair : fragment.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            String key = pair.substring(0, eq);
            String value = pair.substring(eq + 1);
            map.put(key, Uri.decode(value));
        }
        return map;
    }

    private void showReadyState() {
        tvStatus.setVisibility(View.GONE);
        tilNewPassword.setEnabled(true);
        tilConfirmPassword.setEnabled(true);
        btnSetPassword.setEnabled(true);
    }

    private void showInvalidLinkState(String message) {
        recoveryAccessToken = null;
        tilNewPassword.setEnabled(false);
        tilConfirmPassword.setEnabled(false);
        btnSetPassword.setEnabled(false);
        tvStatus.setVisibility(View.VISIBLE);
        tvStatus.setText(message);
        tvStatus.setTextColor(getColor(R.color.absent_red));

        new AlertDialog.Builder(this)
            .setTitle("Reset link problem")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("Go to sign in", (d, w) -> goToLogin())
            .show();
    }

    private void attemptSetNewPassword() {
        if (TextUtils.isEmpty(recoveryAccessToken)) {
            // Defensive: button should already be disabled in this case, but
            // never trust UI state alone for a security-relevant action.
            showInvalidLinkState("This reset link is no longer valid. Please request a new one.");
            return;
        }

        String pass = etNewPassword.getText().toString();
        String confirm = etConfirmPassword.getText().toString();

        if (pass.length() < 6) {
            etNewPassword.setError("Min 6 characters");
            return;
        }
        if (!pass.equals(confirm)) {
            etConfirmPassword.setError("Passwords do not match");
            return;
        }
        if (!NetworkUtils.isConnected(this)) {
            new AlertDialog.Builder(this)
                .setTitle("No internet")
                .setMessage("You need an internet connection to set a new password. Please reconnect and try again.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        btnSetPassword.setEnabled(false);
        btnSetPassword.setText("Updating…");

        ApiClient.getAuthApi().updatePassword("Bearer " + recoveryAccessToken, new UpdatePasswordRequest(pass))
            .enqueue(new Callback<GoTrueSession>() {
                @Override public void onResponse(Call<GoTrueSession> call, Response<GoTrueSession> resp) {
                    if (resp.isSuccessful()) {
                        showSuccessAndGoToLogin();
                    } else {
                        btnSetPassword.setEnabled(true);
                        btnSetPassword.setText("Update password");
                        if (resp.code() == 401 || resp.code() == 403) {
                            showInvalidLinkState("This reset link has expired. Please request a new one from the sign-in screen.");
                        } else {
                            new AlertDialog.Builder(ResetPasswordActivity.this)
                                .setTitle("Couldn't update password")
                                .setMessage(AuthErrorParser.parse(resp))
                                .setPositiveButton("OK", null)
                                .show();
                        }
                    }
                }
                @Override public void onFailure(Call<GoTrueSession> call, Throwable t) {
                    btnSetPassword.setEnabled(true);
                    btnSetPassword.setText("Update password");
                    new AlertDialog.Builder(ResetPasswordActivity.this)
                        .setTitle("Network error")
                        .setMessage("Couldn't reach the server: " + t.getMessage() + ". Please check your connection and try again.")
                        .setPositiveButton("OK", null)
                        .show();
                }
            });
    }

    private void showSuccessAndGoToLogin() {
        new AlertDialog.Builder(this)
            .setTitle("Password updated")
            .setMessage("Your password has been changed. Please sign in with your new password.")
            .setCancelable(false)
            .setPositiveButton("Sign in", (d, w) -> goToLogin())
            .show();
    }

    private void goToLogin() {
        Intent i = new Intent(this, LoginActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
