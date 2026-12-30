// ===============================
// FILE: EmailConfirmedActivity.java
// PURPOSE: Landing screen for the "confirm your email" link Supabase Auth
//          (GoTrue) sends after signup — receives the deep link, shows a
//          simple "email confirmed" success state, and hands the teacher
//          off to LoginActivity with one tap.
//
// HOW THE LINK ARRIVES: by default GoTrue verifies the signup token itself
// and then redirects the browser to:
//   unicheck://confirm-email#access_token=...&refresh_token=...&type=signup&expires_in=...
// (or with error_code/error_description in the fragment if the link was
// already used or has expired) — the same fragment-based shape used by the
// password-recovery link, just with type=signup instead of type=recovery.
// See ResetPasswordActivity for the sibling flow this mirrors.
//
// This screen deliberately does NOT try to save the access/refresh token
// pair as a live session. Confirmation happens once, right after signup,
// before the teacher has ever knowingly authenticated on this device —
// silently signing them in here would skip the normal login screen entirely
// for no real benefit, and would leave a session lying around from a link
// that might be opened on a different device than the one they'll actually
// use day-to-day. Simplest and safest is: confirm, then a normal login.
//
// "confirm-email" must be registered as an allowed Redirect URL in the
// Supabase dashboard (Authentication -> URL Configuration) — see
// AndroidManifest.xml for the matching intent filter, exactly like
// unicheck://reset-password.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.TextView;

import com.google.android.material.button.MaterialButton;

import com.Unicheck.attendance.tracker.R;

import java.util.HashMap;
import java.util.Map;

public class EmailConfirmedActivity extends BaseActivity {

    private TextView tvConfirmMessage;
    private MaterialButton btnContinueLogin;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_email_confirmed);
        setupInsets(findViewById(android.R.id.content));

        tvConfirmMessage = findViewById(R.id.tvConfirmMessage);
        btnContinueLogin = findViewById(R.id.btnContinueLogin);

        btnContinueLogin.setOnClickListener(v -> goToLogin());

        handleLink(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleLink(intent);
    }

    /**
     * Reads the deep link's fragment purely to detect an error case
     * (expired/already-used confirmation link) so we can be honest with
     * the teacher instead of always claiming success. A missing/empty
     * fragment is treated as a plain success — GoTrue only appends
     * error_code/error_description when something went wrong, so "no
     * fragment at all" (e.g. a teacher who reopens this screen from
     * launcher history) is not itself a failure signal here.
     */
    private void handleLink(Intent intent) {
        Uri data = intent != null ? intent.getData() : null;
        String fragment = data != null ? data.getFragment() : null;

        if (TextUtils.isEmpty(fragment)) return;

        Map<String, String> params = parseFragmentParams(fragment);
        String errorCode = params.get("error_code");
        String errorDescription = params.get("error_description");

        if (!TextUtils.isEmpty(errorCode) || !TextUtils.isEmpty(errorDescription)) {
            String friendly = !TextUtils.isEmpty(errorDescription)
                    ? errorDescription.replace('+', ' ')
                    : "This confirmation link is no longer valid.";
            tvConfirmMessage.setText(friendly + " If you still need to confirm your email, please sign up again or request a new link.");
        }
        // On success GoTrue includes type=signup plus a token pair we
        // intentionally don't use (see class header) — nothing further to
        // read here; the default "Email confirmed" copy from the layout
        // already covers it.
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

    private void goToLogin() {
        Intent i = new Intent(this, LoginActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }
}
