// ===============================
// FILE: AdminTeacherCoursesActivity.java
// PURPOSE: Admin-only screen showing ONE teacher's courses (Teacher ->
//          Courses per section 15 of the spec), each with a real student
//          count and real average attendance — computed client-side by
//          joining classes/students/attendance, all read via RLS's
//          admin-read-all policies (003_roles_and_academic_system.sql).
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.AdminCourseAdapter;
import com.Unicheck.attendance.tracker.models.AdminCourseSummary;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.AttendanceResponse;
import com.Unicheck.attendance.tracker.network.ClassResponse;
import com.Unicheck.attendance.tracker.network.StudentResponse;
import com.Unicheck.attendance.tracker.network.SystemConfigResponse;
import com.Unicheck.attendance.tracker.utils.AttendanceCalculator;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdminTeacherCoursesActivity extends BaseActivity {

    private String teacherId, teacherName;
    private TextView tvCount;
    private RecyclerView recycler;
    private AdminCourseAdapter adapter;
    private final List<AdminCourseSummary> courses = new ArrayList<>();

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_admin_teacher_courses);
        setupInsets(findViewById(android.R.id.content));

        teacherId = getIntent().getStringExtra("teacher_id");
        teacherName = getIntent().getStringExtra("teacher_name");
        if (teacherId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(teacherName != null ? teacherName + "'s Courses" : "Courses");
        }

        tvCount = findViewById(R.id.tvCount);
        recycler = findViewById(R.id.recyclerCourses);
        adapter = new AdminCourseAdapter(courses, this::openCourseDetail);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        loadThresholdsThenCourses();
    }

    private void loadThresholdsThenCourses() {
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        ApiClient.getApi(this).getSystemConfig().enqueue(new Callback<List<SystemConfigResponse>>() {
            @Override public void onResponse(Call<List<SystemConfigResponse>> call, Response<List<SystemConfigResponse>> resp) {
                if (resp.isSuccessful() && resp.body() != null && !resp.body().isEmpty()) {
                    SystemConfigResponse cfg = resp.body().get(0);
                    adapter.setThresholds(cfg.getGoodThreshold(), cfg.getWarningThreshold(), cfg.getCriticalThreshold());
                }
                loadCourses();
            }
            @Override public void onFailure(Call<List<SystemConfigResponse>> call, Throwable t) { loadCourses(); }
        });
    }

    private void loadCourses() {
        // NOTE: getMyClasses() is named from the teacher's-eye view — for an
        // admin, "classes_select_admin" RLS (003_roles_and_academic_system.sql)
        // makes this same call return every course in the system; filtered
        // here client-side down to this one teacher's courses.
        ApiClient.getApi(this).getMyClasses().enqueue(new Callback<List<ClassResponse>>() {
            @Override public void onResponse(Call<List<ClassResponse>> call, Response<List<ClassResponse>> resp) {
                List<ClassResponse> teacherClasses = new ArrayList<>();
                if (resp.isSuccessful() && resp.body() != null) {
                    for (ClassResponse c : resp.body()) {
                        if (teacherId.equals(c.getOwnerId())) teacherClasses.add(c);
                    }
                }
                loadStudentsAndAttendance(teacherClasses);
            }
            @Override public void onFailure(Call<List<ClassResponse>> call, Throwable t) {
                Toast.makeText(AdminTeacherCoursesActivity.this, "Couldn't load courses: " + t.getMessage(), Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    private void loadStudentsAndAttendance(List<ClassResponse> teacherClasses) {
        if (teacherClasses.isEmpty()) { render(); return; }

        ApiClient.getApi(this).getAllVisibleStudents().enqueue(new Callback<List<StudentResponse>>() {
            @Override public void onResponse(Call<List<StudentResponse>> call, Response<List<StudentResponse>> studentResp) {
                Map<String, Integer> studentCountByClass = new HashMap<>();
                if (studentResp.isSuccessful() && studentResp.body() != null) {
                    for (StudentResponse s : studentResp.body()) {
                        studentCountByClass.merge(s.getClassId(), 1, Integer::sum);
                    }
                }

                ApiClient.getApi(AdminTeacherCoursesActivity.this)
                    .getAttendanceByOwner("eq." + teacherId)
                    .enqueue(new Callback<List<AttendanceResponse>>() {
                        @Override public void onResponse(Call<List<AttendanceResponse>> attResp, Response<List<AttendanceResponse>> resp) {
                            Map<String, int[]> attendanceByClass = new HashMap<>(); // classId -> [present, total]
                            if (resp.isSuccessful() && resp.body() != null) {
                                for (AttendanceResponse a : resp.body()) {
                                    int[] counts = attendanceByClass.computeIfAbsent(a.getClassId(), k -> new int[2]);
                                    counts[1]++;
                                    if ("present".equals(a.getStatus())) counts[0]++;
                                }
                            }
                            buildSummaries(teacherClasses, studentCountByClass, attendanceByClass);
                        }
                        @Override public void onFailure(Call<List<AttendanceResponse>> call, Throwable t) {
                            buildSummaries(teacherClasses, studentCountByClass, new HashMap<>());
                        }
                    });
            }
            @Override public void onFailure(Call<List<StudentResponse>> call, Throwable t) {
                buildSummaries(teacherClasses, new HashMap<>(), new HashMap<>());
            }
        });
    }

    private void buildSummaries(List<ClassResponse> teacherClasses, Map<String, Integer> studentCountByClass, Map<String, int[]> attendanceByClass) {
        courses.clear();
        for (ClassResponse c : teacherClasses) {
            AdminCourseSummary summary = new AdminCourseSummary();
            summary.courseId = c.getId();
            summary.courseName = c.getClassName();
            summary.section = c.getSection();
            summary.studentCount = studentCountByClass.getOrDefault(c.getId(), 0);
            int[] counts = attendanceByClass.get(c.getId());
            summary.presentAttendanceRecords = counts != null ? counts[0] : 0;
            summary.totalAttendanceRecords = counts != null ? counts[1] : 0;
            summary.averageAttendancePercent = AttendanceCalculator.percentage(summary.presentAttendanceRecords, summary.totalAttendanceRecords);
            courses.add(summary);
        }
        render();
    }

    private void render() {
        adapter.notifyDataSetChanged();
        tvCount.setText(courses.size() + (courses.size() == 1 ? " course" : " courses"));
        boolean empty = courses.isEmpty();
        findViewById(R.id.tvEmptyState).setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        recycler.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void openCourseDetail(AdminCourseSummary c) {
        Intent i = new Intent(this, AdminCourseDetailActivity.class);
        i.putExtra("course_id", c.courseId);
        i.putExtra("course_name", c.courseName);
        i.putExtra("teacher_id", teacherId);
        startActivity(i);
    }

    @Override public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
