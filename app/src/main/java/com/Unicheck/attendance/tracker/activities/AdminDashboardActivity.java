// ===============================
// FILE: AdminDashboardActivity.java
// PURPOSE: Landing screen for a logged-in "admin" role account (see
//          RoleRouter). Shows real system-wide counts pulled from
//          Supabase (admins have read-all RLS policies on
//          profiles/classes/students, see
//          supabase/003_roles_and_academic_system.sql section 8-9).
//
// PHASE NOTE: this is the Phase 2 baseline. Teacher Management, Routine
// Management, and Exam Routine screens are built in Phases 6-7. Per the
// "no dead buttons" rule, those three buttons here are NOT wired to do
// nothing silently — they show an explicit "not built yet" message so
// nothing looks broken or fake in the meantime.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.ClassResponse;
import com.Unicheck.attendance.tracker.network.ProfileResponse;
import com.Unicheck.attendance.tracker.network.StudentResponse;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import java.util.List;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdminDashboardActivity extends BaseActivity {

    private SessionManager session;
    private TextView tvWelcome, tvTeacherCount, tvStudentCount, tvCourseCount;
    private int teacherCount = -1, studentCount = -1, courseCount = -1;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_admin_dashboard);
        setupInsets(findViewById(android.R.id.content));
        setSupportActionBar((Toolbar) findViewById(R.id.toolbar));

        session = new SessionManager(this);
        tvWelcome = findViewById(R.id.tvWelcome);
        tvTeacherCount = findViewById(R.id.tvTeacherCount);
        tvStudentCount = findViewById(R.id.tvStudentCount);
        tvCourseCount = findViewById(R.id.tvCourseCount);
        tvWelcome.setText("Hello, " + session.getFullName() + " 👋");

        findViewById(R.id.btnTeacherManagement).setOnClickListener(v ->
            startActivity(new Intent(this, TeacherManagementActivity.class)));
        findViewById(R.id.btnRoutineManagement).setOnClickListener(v ->
            startActivity(new Intent(this, RoutineManagementActivity.class)));
        findViewById(R.id.btnExamRoutine).setOnClickListener(v ->
            startActivity(new Intent(this, ExamRoutineActivity.class)));
        findViewById(R.id.btnAttendanceRatio).setOnClickListener(v ->
            startActivity(new Intent(this, AdminAttendanceRatioActivity.class)));
    }

    @Override protected void onResume() {
        super.onResume();
        loadStats();
    }

    private void loadStats() {
        if (!NetworkUtils.isConnected(this)) {
            tvTeacherCount.setText("—");
            tvStudentCount.setText("—");
            tvCourseCount.setText("—");
            Toast.makeText(this, "Connect to the internet to load system stats.", Toast.LENGTH_SHORT).show();
            return;
        }

        // NOTE: getMyProfile() is named from the single-user's-eye view (no
        // id filter is sent — RLS alone decides what comes back). For a
        // normal caller, RLS's "profiles_select_own" limits this to their
        // own row. For an admin, the ADDITIONAL "profiles_select_admin_all"
        // policy (003_roles_and_academic_system.sql) makes this same call
        // return every profile in the system — which is what's used here
        // to get real teacher/student counts, not fabricated ones.
        ApiClient.getApi(this).getMyProfile().enqueue(new Callback<List<ProfileResponse>>() {
            @Override public void onResponse(Call<List<ProfileResponse>> call, Response<List<ProfileResponse>> resp) {
                if (resp.isSuccessful() && resp.body() != null) {
                    teacherCount = 0; studentCount = 0;
                    for (ProfileResponse p : resp.body()) {
                        if ("teacher".equals(p.getRole())) teacherCount++;
                        else if ("student".equals(p.getRole())) studentCount++;
                    }
                }
                loadClassesAndStudents();
            }
            @Override public void onFailure(Call<List<ProfileResponse>> call, Throwable t) {
                loadClassesAndStudents();
            }
        });
    }

    private void loadClassesAndStudents() {
        // NOTE: getMyClasses() is named from the teacher's-eye view (no
        // owner_id filter is sent — RLS alone decides what comes back, see
        // SupabaseApi.java). For a teacher, RLS's "classes_select_own"
        // policy limits this to their own classes. For an admin, the
        // ADDITIONAL "classes_select_admin" policy added in
        // 003_roles_and_academic_system.sql (Postgres OR's matching RLS
        // policies together) makes this same call return every course in
        // the system — which is exactly what's wanted here.
        ApiClient.getApi(this).getMyClasses().enqueue(new Callback<List<ClassResponse>>() {
            @Override public void onResponse(Call<List<ClassResponse>> call, Response<List<ClassResponse>> resp) {
                if (resp.isSuccessful() && resp.body() != null) {
                    courseCount = resp.body().size();
                }
                renderStats();
            }
            @Override public void onFailure(Call<List<ClassResponse>> call, Throwable t) {
                renderStats();
            }
        });
    }

    private void renderStats() {
        tvTeacherCount.setText(teacherCount >= 0 ? String.valueOf(teacherCount) : "—");
        tvStudentCount.setText(studentCount >= 0 ? String.valueOf(studentCount) : "—");
        tvCourseCount.setText(courseCount >= 0 ? String.valueOf(courseCount) : "—");
    }

    @Override public boolean onCreateOptionsMenu(Menu m) { getMenuInflater().inflate(R.menu.menu_main, m); return true; }
    @Override public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_logout) { performLogout(); return true; }
        return super.onOptionsItemSelected(item);
    }

    private void performLogout() {
        String accessToken = session.getAccessToken();
        session.logout();
        startActivity(new Intent(this, LoginActivity.class));
        finish();
        if (!accessToken.isEmpty()) {
            ApiClient.getAuthApi().signOut("Bearer " + accessToken).enqueue(new Callback<Void>() {
                @Override public void onResponse(Call<Void> call, Response<Void> resp) { }
                @Override public void onFailure(Call<Void> call, Throwable t) { }
            });
        }
    }
}
