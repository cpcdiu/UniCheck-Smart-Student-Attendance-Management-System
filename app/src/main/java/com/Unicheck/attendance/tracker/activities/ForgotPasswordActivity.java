// ===============================
// FILE: ForgotPasswordActivity.java
// PURPOSE: Step 1 of the "Forgot Password" flow — teacher enters their
//          registered email, we ask Supabase Auth (GoTrue) to send a
//          password-reset email containing a secure, time-limited link.
//
// SECURITY NOTE (does not leak account existence): GoTrue's /auth/v1/recover
// endpoint always answers HTTP 200 whether or not the given email actually
// belongs to a registered teacher — this is deliberate anti-enumeration
// behavior on Supabase's side, so a malicious caller can't use this screen
// to test which email addresses have accounts. This activity mirrors that
// by always showing the same success message regardless of the outcome,
// UNLESS the request itself failed for a reason unrelated to whether the
// account exists (e.g. no internet, rate limited, malformed email) — those
// still get a distinct, honest error so a teacher isn't left thinking an
// email was sent when the request never went through at all.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.auth.RecoverRequest;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ForgotPasswordActivity extends BaseActivity {

    // Must exactly match an allowed "Redirect URL" configured in the
    // Supabase dashboard (Authentication → URL Configuration), or GoTrue
    // silently falls back to its own default Site URL instead of this deep
    // link, and the reset link would open a browser instead of the app.
    // See ResetPasswordActivity / AndroidManifest.xml for the matching
    // intent filter that receives this same URL.
    private static final String RESET_REDIRECT_URL = "unicheck://reset-password";

    private TextInputEditText etEmail;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_forgot_password);
        setupInsets(findViewById(android.R.id.content));

        etEmail = findViewById(R.id.etEmail);
        MaterialButton btnSend = findViewById(R.id.btnSendReset);
        TextView tvBack = findViewById(R.id.tvBackToLogin);

        btnSend.setOnClickListener(v -> attemptSendResetLink());
        tvBack.setOnClickListener(v -> { finish(); });
    }

    private void attemptSendResetLink() {
        String email = etEmail.getText().toString().trim();

        if (TextUtils.isEmpty(email)) {
            etEmail.setError("Enter your email");
            return;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email address");
            return;
        }
        if (!NetworkUtils.isConnected(this)) {
            new AlertDialog.Builder(this)
                .setTitle("No internet")
                .setMessage("You need an internet connection to request a password reset. Please reconnect and try again.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Sending reset link…");
        pd.setCancelable(false);
        pd.show();

        ApiClient.getAuthApi().recoverPassword(new RecoverRequest(email), RESET_REDIRECT_URL)
            .enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                    pd.dismiss();
                    if (resp.isSuccessful()) {
                        showSentConfirmation(email);
                    } else if (resp.code() == 429) {
                        // Genuine rate limiting is worth surfacing distinctly —
                        // it's not about whether the account exists, it's "you
                        // (or someone) already asked recently, wait a bit."
                        new AlertDialog.Builder(ForgotPasswordActivity.this)
                            .setTitle("Please wait")
                            .setMessage("Too many reset requests. Please wait a few minutes before trying again.")
                            .setPositiveButton("OK", null)
                            .show();
                    } else {
                        // A real request failure (malformed body, server error,
                        // etc.) — distinct from "email not found", which GoTrue
                        // never actually reports here.
                        new AlertDialog.Builder(ForgotPasswordActivity.this)
                            .setTitle("Couldn't send reset link")
                            .setMessage("Something went wrong (code " + resp.code() + "). Please try again.")
                            .setPositiveButton("OK", null)
                            .show();
                    }
                }
                @Override public void onFailure(Call<Void> call, Throwable t) {
                    pd.dismiss();
                    new AlertDialog.Builder(ForgotPasswordActivity.this)
                        .setTitle("Network error")
                        .setMessage("Couldn't reach the server: " + t.getMessage() + ". Please check your connection and try again.")
                        .setPositiveButton("OK", null)
                        .show();
                }
            });
    }

    /**
     * Deliberately generic: does not confirm or deny whether an account
     * exists for the entered email, matching GoTrue's own anti-enumeration
     * behavior (see class header).
     */
    private void showSentConfirmation(String email) {
        new AlertDialog.Builder(this)
            .setTitle("Check your email")
            .setMessage("If an account exists for " + email + ", a password reset link has been sent. " +
                    "Open it on this device to set a new password. The link expires after a short time — " +
                    "if it doesn't work, just request a new one.")
            .setCancelable(false)
            .setPositiveButton("Back to sign in", (d, w) -> {
                startActivity(new Intent(ForgotPasswordActivity.this, LoginActivity.class));
                finish();
            })
            .show();
    }
}
