// ===============================
// FILE: RegisterActivity.java
// PURPOSE: Creates a new UniCheck account (student or teacher — admin
//          accounts are promoted by an existing admin, not self-service)
//          using Supabase Auth (GoTrue) — no custom "teachers"/"students"
//          auth table, no locally-cached password, ever.
//
// This replaces a previous version that inserted a row into a hand-rolled
// "teachers" table with a PLAINTEXT password column, and separately cached
// that same plaintext password in local SQLite for offline login. Supabase
// Auth now owns password storage entirely (hashed, salted, never readable
// by this app or anyone with database access) — see supabase/001_schema.sql
// for the accompanying handle_new_user() trigger that creates a matching
// public.profiles row automatically the moment signup succeeds, and
// supabase/003_roles_and_academic_system.sql for the role/student_id_number/
// guardian_name fields that trigger now also reads out of signup metadata.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Patterns;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.auth.AuthErrorParser;
import com.Unicheck.attendance.tracker.auth.GoTrueSession;
import com.Unicheck.attendance.tracker.auth.SignUpRequest;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.sync.SyncManager;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RegisterActivity extends BaseActivity {

    // Must exactly match an allowed "Redirect URL" configured in the
    // Supabase dashboard (Authentication → URL Configuration), or GoTrue
    // silently falls back to its own default Site URL instead of this deep
    // link, and the confirmation link would open a browser instead of the
    // app — same requirement as RESET_REDIRECT_URL in ForgotPasswordActivity.
    // See EmailConfirmedActivity / AndroidManifest.xml for the matching
    // intent filter that receives this same URL.
    private static final String CONFIRM_REDIRECT_URL = "unicheck://confirm-email";

    private TextInputEditText etName, etEmail, etPass, etConfirm, etStudentId, etGuardianName;
    private TextInputLayout tilStudentId, tilGuardianName;
    private MaterialButtonToggleGroup toggleRole;
    private SessionManager session;
    private boolean isStudent = true; // Student tab is checked by default in the layout

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_register);
        setupInsets(findViewById(android.R.id.content));
        session = new SessionManager(this);

        etName    = findViewById(R.id.etFullName);
        etEmail   = findViewById(R.id.etUsername); // layout id unchanged; field is now an email address
        etPass    = findViewById(R.id.etPassword);
        etConfirm = findViewById(R.id.etConfirmPassword);
        etStudentId = findViewById(R.id.etStudentId);
        etGuardianName = findViewById(R.id.etGuardianName);
        tilStudentId = findViewById(R.id.tilStudentId);
        tilGuardianName = findViewById(R.id.tilGuardianName);
        toggleRole = findViewById(R.id.toggleRole);
        Button btn = findViewById(R.id.btnRegister);
        TextView lnk = findViewById(R.id.tvLoginLink);

        toggleRole.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            isStudent = checkedId == R.id.btnRoleStudent;
            updateStudentFieldsVisibility();
        });
        updateStudentFieldsVisibility();

        btn.setOnClickListener(v -> attemptRegister());
        lnk.setOnClickListener(v -> { startActivity(new Intent(this, LoginActivity.class)); finish(); });
    }

    private void updateStudentFieldsVisibility() {
        int visibility = isStudent ? android.view.View.VISIBLE : android.view.View.GONE;
        tilStudentId.setVisibility(visibility);
        tilGuardianName.setVisibility(visibility);
    }

    private void attemptRegister() {
        String name    = etName.getText().toString().trim();
        String email   = etEmail.getText().toString().trim();
        String pass    = etPass.getText().toString();
        String confirm = etConfirm.getText().toString();
        String studentId = etStudentId.getText().toString().trim();
        String guardianName = etGuardianName.getText().toString().trim();

        if (TextUtils.isEmpty(name))  { etName.setError("Enter your full name"); return; }
        if (TextUtils.isEmpty(email)) { etEmail.setError("Enter your email"); return; }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { etEmail.setError("Enter a valid email address"); return; }
        // Supabase Auth's default minimum password length is 6 characters.
        if (pass.length() < 6)       { etPass.setError("Min 6 characters"); return; }
        if (!pass.equals(confirm))   { etConfirm.setError("Passwords do not match"); return; }
        if (isStudent) {
            if (TextUtils.isEmpty(studentId)) { etStudentId.setError("Enter your Student ID"); return; }
            if (TextUtils.isEmpty(guardianName)) { etGuardianName.setError("Enter your guardian's name"); return; }
        }

        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required to register.", Toast.LENGTH_LONG).show();
            return;
        }

        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Creating account…"); pd.setCancelable(false); pd.show();

        SignUpRequest request = isStudent
            ? new SignUpRequest(email, pass, name, "student", studentId, guardianName)
            : new SignUpRequest(email, pass, name, "teacher");

        ApiClient.getAuthApi().signUp(request, CONFIRM_REDIRECT_URL)
            .enqueue(new Callback<GoTrueSession>() {
                @Override public void onResponse(Call<GoTrueSession> call, Response<GoTrueSession> resp) {
                    if (!resp.isSuccessful() || resp.body() == null) {
                        pd.dismiss();
                        Toast.makeText(RegisterActivity.this, AuthErrorParser.parse(resp), Toast.LENGTH_LONG).show();
                        return;
                    }
                    GoTrueSession result = resp.body();
                    if (result.hasActiveSession()) {
                        // "Confirm email" is OFF in the Supabase project — the
                        // account is immediately usable. Save the session and
                        // proceed to the right dashboard, same flow as a
                        // normal login. fullRestoreFromCloud rebuilds the
                        // TEACHER-specific local SQLite cache — meaningless
                        // (and wasted work) for a brand-new student account,
                        // so it only runs for the teacher path.
                        session.saveSession(result);
                        if (isStudent) {
                            pd.dismiss();
                            goToDashboard();
                        } else {
                            pd.setMessage("Setting things up…");
                            new SyncManager(RegisterActivity.this).fullRestoreFromCloud(
                                session.getUserId(), new SyncManager.RestoreCallback() {
                                    @Override public void onSuccess(int classes, int students, int attendance) {
                                        pd.dismiss();
                                        runOnUiThread(RegisterActivity.this::goToDashboard);
                                    }
                                    @Override public void onFailure(String msg) {
                                        pd.dismiss();
                                        // A brand-new account has nothing to lose from a
                                        // failed restore (there's nothing to restore yet
                                        // on a genuinely first-ever signup) — but if this
                                        // failure is actually a schema/setup problem
                                        // (see PostgrestErrorParser), silently continuing
                                        // to the dashboard would hide exactly the signal
                                        // that something needs fixing before this account
                                        // can ever save data. Show it, then continue.
                                        runOnUiThread(() -> {
                                            Toast.makeText(RegisterActivity.this, msg, Toast.LENGTH_LONG).show();
                                            goToDashboard();
                                        });
                                    }
                                });
                        }
                    } else {
                        // "Confirm email" is ON — the account exists but has
                        // no session yet. There is nothing to save and no
                        // dashboard to show; the user must confirm their
                        // email first, then log in normally.
                        pd.dismiss();
                        new androidx.appcompat.app.AlertDialog.Builder(RegisterActivity.this)
                            .setTitle("Check your email")
                            .setMessage("We've sent a confirmation link to " + email +
                                    ". Please confirm your email, then sign in.")
                            .setPositiveButton("OK", (dialog, which) -> {
                                startActivity(new Intent(RegisterActivity.this, LoginActivity.class));
                                finish();
                            })
                            .setCancelable(false)
                            .show();
                    }
                }
                @Override public void onFailure(Call<GoTrueSession> call, Throwable t) {
                    pd.dismiss();
                    Toast.makeText(RegisterActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
    }

    private void goToDashboard() {
        Toast.makeText(this, "Welcome!", Toast.LENGTH_SHORT).show();
        // Signup just happened in this same request cycle, so the role is
        // already known from the response's user_metadata — no need for
        // RoleRouter's extra network round trip here (see RoleRouter's
        // class comment for why it re-checks the database in the general
        // case instead of trusting this cached value everywhere).
        Intent target = isStudent
            ? new Intent(this, StudentDashboardActivity.class)
            : new Intent(this, MainActivity.class);
        startActivity(target);
        finish();
    }
}
