// ===============================
// FILE: StudentDashboardActivity.java
// PURPOSE: Landing screen for a logged-in "student" role account (see
//          RoleRouter). Shows the student's own enrolled courses (from
//          public.enrollments) joined against their own attendance
//          (public.attendance, RLS-scoped to their own roster rows), with
//          computed per-course/overall percentages, low-attendance
//          warnings, and an attendance-goal calculator — all real
//          arithmetic (see AttendanceCalculator), never fabricated numbers.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.EnrolledCourseAdapter;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.AttendanceResponse;
import com.Unicheck.attendance.tracker.network.EnrollmentResponse;
import com.Unicheck.attendance.tracker.network.ExamResponse;
import com.Unicheck.attendance.tracker.network.RoutineResponse;
import com.Unicheck.attendance.tracker.network.SystemConfigResponse;
import com.Unicheck.attendance.tracker.utils.AttendanceCalculator;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import android.view.View;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

public class StudentDashboardActivity extends BaseActivity {

    private SessionManager session;
    private TextView tvWelcome, tvStudentId, tvOverallAttendance, tvEmptyState, tvWarning;
    private View cardWarning;
    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView recyclerCourses;
    private EnrolledCourseAdapter adapter;
    private final List<EnrollmentResponse> enrollments = new ArrayList<>();
    private final Map<String, int[]> attendanceByStudentRowId = new HashMap<>(); // studentRowId -> [present, total]
    private String studyMaterialsUrl = "https://classroom.google.com"; // overwritten by system_config once loaded

    // Defaults mirror system_config's own DB defaults (003_roles_and_academic_system.sql)
    // so the UI is sensible even before the config finishes loading.
    private double goodThreshold = 80.0, warningThreshold = 75.0, criticalThreshold = 40.0;
    private int pendingCalls = 0;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_student_dashboard);
        setupInsets(findViewById(android.R.id.content));
        setSupportActionBar((Toolbar) findViewById(R.id.toolbar));

        session = new SessionManager(this);

        tvWelcome = findViewById(R.id.tvWelcome);
        tvStudentId = findViewById(R.id.tvStudentId);
        tvOverallAttendance = findViewById(R.id.tvOverallAttendance);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        tvWarning = findViewById(R.id.tvWarning);
        cardWarning = findViewById(R.id.cardWarning);
        swipeRefresh = findViewById(R.id.swipeRefresh);
        recyclerCourses = findViewById(R.id.recyclerCourses);

        tvWelcome.setText("Hello, " + session.getFullName() + " 👋");
        String sid = session.getStudentId();
        tvStudentId.setText(sid != null && !sid.isEmpty() ? "Student ID: " + sid : "Profile active");

        adapter = new EnrolledCourseAdapter(enrollments, this::showCourseDetail);
        recyclerCourses.setLayoutManager(new LinearLayoutManager(this));
        recyclerCourses.setAdapter(adapter);

        findViewById(R.id.btnStudyMaterials).setOnClickListener(v -> openStudyMaterials());
        findViewById(R.id.btnMyRoutine).setOnClickListener(v -> showMyRoutine());
        findViewById(R.id.btnMyExams).setOnClickListener(v -> showMyExams());

        swipeRefresh.setOnRefreshListener(this::refreshData);
        swipeRefresh.setColorSchemeResources(R.color.primary);
        swipeRefresh.setProgressBackgroundColorSchemeResource(R.color.surface);
    }

    @Override protected void onResume() {
        super.onResume();
        refreshData();
    }

    private void refreshData() {
        pendingCalls = 2; // config + enrollments (attendance is nested)
        swipeRefresh.setRefreshing(true);
        loadSystemConfig();
        loadEnrollmentsThenAttendance();
    }

    private void checkFinished() {
        pendingCalls--;
        if (pendingCalls <= 0) {
            swipeRefresh.setRefreshing(false);
            renderAll();
        }
    }

    private void loadEnrollmentsThenAttendance() {
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required to load your courses.", Toast.LENGTH_SHORT).show();
            checkFinished();
            return;
        }
        ApiClient.getApi(this).getMyEnrollments().enqueue(new Callback<List<EnrollmentResponse>>() {
            @Override public void onResponse(Call<List<EnrollmentResponse>> call, Response<List<EnrollmentResponse>> resp) {
                enrollments.clear();
                if (resp.isSuccessful() && resp.body() != null) {
                    enrollments.addAll(resp.body());
                }
                loadAttendance();
            }
            @Override public void onFailure(Call<List<EnrollmentResponse>> call, Throwable t) {
                Toast.makeText(StudentDashboardActivity.this, "Couldn't load your courses: " + t.getMessage(), Toast.LENGTH_LONG).show();
                checkFinished();
            }
        });
    }

    private void loadAttendance() {
        ApiClient.getApi(this).getMyAttendance().enqueue(new Callback<List<AttendanceResponse>>() {
            @Override public void onResponse(Call<List<AttendanceResponse>> call, Response<List<AttendanceResponse>> resp) {
                attendanceByStudentRowId.clear();
                if (resp.isSuccessful() && resp.body() != null) {
                    for (AttendanceResponse a : resp.body()) {
                        int[] counts = attendanceByStudentRowId.computeIfAbsent(a.getStudentId(), k -> new int[2]);
                        counts[1]++; // total
                        if ("present".equals(a.getStatus())) counts[0]++; // present
                    }
                }
                checkFinished();
            }
            @Override public void onFailure(Call<List<AttendanceResponse>> call, Throwable t) {
                Toast.makeText(StudentDashboardActivity.this, "Couldn't load attendance: " + t.getMessage(), Toast.LENGTH_LONG).show();
                checkFinished();
            }
        });
    }

    private void loadSystemConfig() {
        if (!NetworkUtils.isConnected(this)) {
            checkFinished();
            return;
        }
        ApiClient.getApi(this).getSystemConfig().enqueue(new Callback<List<SystemConfigResponse>>() {
            @Override public void onResponse(Call<List<SystemConfigResponse>> call, Response<List<SystemConfigResponse>> resp) {
                if (resp.isSuccessful() && resp.body() != null && !resp.body().isEmpty()) {
                    SystemConfigResponse cfg = resp.body().get(0);
                    goodThreshold = cfg.getGoodThreshold();
                    warningThreshold = cfg.getWarningThreshold();
                    criticalThreshold = cfg.getCriticalThreshold();
                    studyMaterialsUrl = cfg.getStudyMaterialsUrl();
                    adapter.setThresholds(goodThreshold, warningThreshold, criticalThreshold);
                }
                checkFinished();
            }
            @Override public void onFailure(Call<List<SystemConfigResponse>> call, Throwable t) {
                checkFinished();
            }
        });
    }

    /** Recomputes and redraws everything from whatever data has loaded so far — safe to call multiple times in any order. */
    private void renderAll() {
        adapter.setAttendanceCounts(attendanceByStudentRowId);
        adapter.notifyDataSetChanged();

        boolean empty = enrollments.isEmpty();
        tvEmptyState.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        recyclerCourses.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);

        int totalPresent = 0, totalClasses = 0;
        List<String> warnings = new ArrayList<>();
        for (EnrollmentResponse e : enrollments) {
            int[] counts = attendanceByStudentRowId.get(e.getStudentRowId());
            int present = counts != null ? counts[0] : 0;
            int total = counts != null ? counts[1] : 0;
            totalPresent += present;
            totalClasses += total;

            AttendanceCalculator.Status status = AttendanceCalculator.statusFor(present, total, goodThreshold, warningThreshold, criticalThreshold);
            double pct = AttendanceCalculator.percentage(present, total);
            if (status == AttendanceCalculator.Status.CRITICAL) {
                warnings.add(0, "🔴 Critical Attendance: Your " + e.getCourseName() + " attendance is critically low (" + Math.round(pct) + "%).");
            } else if (status == AttendanceCalculator.Status.LOW || status == AttendanceCalculator.Status.WARNING) {
                warnings.add("⚠️ Low Attendance: Your " + e.getCourseName() + " attendance is " + Math.round(pct) + "%. Please attend upcoming classes regularly.");
            }
        }

        if (totalClasses > 0) {
            double overallPct = AttendanceCalculator.percentage(totalPresent, totalClasses);
            tvOverallAttendance.setText(String.format(java.util.Locale.US,
                "Overall: %.1f%%  •  %d present / %d classes", overallPct, totalPresent, totalClasses));
        } else {
            tvOverallAttendance.setText("No attendance recorded yet");
        }

        if (warnings.isEmpty()) {
            cardWarning.setVisibility(android.view.View.GONE);
        } else {
            tvWarning.setText(android.text.TextUtils.join("\n\n", warnings));
            cardWarning.setVisibility(android.view.View.VISIBLE);
        }
    }

    private void showCourseDetail(EnrollmentResponse e) {
        int[] counts = attendanceByStudentRowId.get(e.getStudentRowId());
        int present = counts != null ? counts[0] : 0;
        int total = counts != null ? counts[1] : 0;
        double pct = AttendanceCalculator.percentage(present, total);

        StringBuilder msg = new StringBuilder();
        msg.append(String.format(java.util.Locale.US, "Present: %d / %d classes (%.1f%%)\n", present, total, pct));

        if (pct < warningThreshold) {
            int needed = AttendanceCalculator.classesNeededForTarget(present, total, warningThreshold);
            if (needed >= 0) {
                msg.append("\nAttend the next ").append(needed)
                   .append(needed == 1 ? " class" : " classes")
                   .append(" in a row to reach ").append((int) warningThreshold).append("%.");
            }
        } else {
            double missNext2 = AttendanceCalculator.projectMissingNext(present, total, 2);
            msg.append(String.format(java.util.Locale.US, "\nIf you miss the next 2 classes: %.1f%%", missNext2));
        }

        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(e.getCourseName())
            .setMessage(msg.toString())
            .setPositiveButton("OK", null)
            .show();
    }

    private void openStudyMaterials() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(studyMaterialsUrl)));
        } catch (Exception e) {
            Toast.makeText(this, "Couldn't open Study Materials link.", Toast.LENGTH_SHORT).show();
        }
    }

    private static final String[] DAY_NAMES = {"Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"};

    /**
     * "routines_select_relevant" RLS (003_roles_and_academic_system.sql)
     * already scopes an unfiltered GET /rest/v1/routines to only this
     * student's enrolled courses — the courseIds() set below is used just
     * to build a courseId -> course name lookup for display, not as a
     * security filter (RLS is what actually enforces that).
     */
    private void showMyRoutine() {
        if (enrollments.isEmpty()) {
            Toast.makeText(this, "You're not enrolled in any courses yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        Map<String, String> courseNameById = courseNameLookup();
        ApiClient.getApi(this).getAllVisibleRoutines().enqueue(new Callback<List<RoutineResponse>>() {
            @Override public void onResponse(Call<List<RoutineResponse>> call, Response<List<RoutineResponse>> resp) {
                List<RoutineResponse> mine = new ArrayList<>();
                if (resp.isSuccessful() && resp.body() != null) mine.addAll(resp.body());
                if (mine.isEmpty()) {
                    Toast.makeText(StudentDashboardActivity.this, "No routine has been scheduled for your courses yet.", Toast.LENGTH_SHORT).show();
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (RoutineResponse r : mine) {
                    String day = (r.getDayOfWeek() >= 0 && r.getDayOfWeek() < DAY_NAMES.length) ? DAY_NAMES[r.getDayOfWeek()] : "?";
                    String courseName = courseNameById.getOrDefault(r.getCourseId(), "Unknown course");
                    String room = (r.getRoom() != null && !r.getRoom().isEmpty()) ? " • " + r.getRoom() : "";
                    sb.append(courseName).append("\n")
                      .append(day).append("  ").append(trimSeconds(r.getStartTime())).append("–").append(trimSeconds(r.getEndTime())).append(room)
                      .append("\n\n");
                }
                new androidx.appcompat.app.AlertDialog.Builder(StudentDashboardActivity.this)
                    .setTitle("My Routine")
                    .setMessage(sb.toString().trim())
                    .setPositiveButton("OK", null)
                    .show();
            }
            @Override public void onFailure(Call<List<RoutineResponse>> call, Throwable t) {
                Toast.makeText(StudentDashboardActivity.this, "Couldn't load routine: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showMyExams() {
        if (enrollments.isEmpty()) {
            Toast.makeText(this, "You're not enrolled in any courses yet.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        Map<String, String> courseNameById = courseNameLookup();
        ApiClient.getApi(this).getAllVisibleExams().enqueue(new Callback<List<ExamResponse>>() {
            @Override public void onResponse(Call<List<ExamResponse>> call, Response<List<ExamResponse>> resp) {
                List<ExamResponse> mine = new ArrayList<>();
                if (resp.isSuccessful() && resp.body() != null) mine.addAll(resp.body());
                if (mine.isEmpty()) {
                    Toast.makeText(StudentDashboardActivity.this, "No exams have been scheduled for your courses yet.", Toast.LENGTH_SHORT).show();
                    return;
                }
                StringBuilder sb = new StringBuilder();
                for (ExamResponse e : mine) {
                    String courseName = courseNameById.getOrDefault(e.getCourseId(), "Unknown course");
                    String room = (e.getRoom() != null && !e.getRoom().isEmpty()) ? " • " + e.getRoom() : "";
                    sb.append(courseName).append(" — ").append(capitalize(e.getExamType())).append("\n")
                      .append(e.getExamDate()).append("  ").append(trimSeconds(e.getStartTime())).append("–").append(trimSeconds(e.getEndTime())).append(room)
                      .append("\n\n");
                }
                new androidx.appcompat.app.AlertDialog.Builder(StudentDashboardActivity.this)
                    .setTitle("Upcoming Exams")
                    .setMessage(sb.toString().trim())
                    .setPositiveButton("OK", null)
                    .show();
            }
            @Override public void onFailure(Call<List<ExamResponse>> call, Throwable t) {
                Toast.makeText(StudentDashboardActivity.this, "Couldn't load exams: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private Map<String, String> courseNameLookup() {
        Map<String, String> m = new HashMap<>();
        for (EnrollmentResponse e : enrollments) m.put(e.getCourseId(), e.getCourseName());
        return m;
    }

    private static String trimSeconds(String t) { return (t != null && t.length() >= 5) ? t.substring(0, 5) : (t == null ? "" : t); }
    private static String capitalize(String s) { return (s == null || s.isEmpty()) ? "" : Character.toUpperCase(s.charAt(0)) + s.substring(1); }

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
