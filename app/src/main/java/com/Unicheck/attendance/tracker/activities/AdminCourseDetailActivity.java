// ===============================
// FILE: AdminCourseDetailActivity.java
// PURPOSE: Deepest level of the admin drill-down (Teacher -> Courses ->
//          Students -> Attendance, section 15 of the spec). Read-only —
//          admin can view, not mark/edit attendance; that stays exclusive
//          to the owning teacher via the existing MarkAttendanceActivity.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.AdminStudentAdapter;
import com.Unicheck.attendance.tracker.models.AdminStudentRow;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.AttendanceResponse;
import com.Unicheck.attendance.tracker.network.StudentResponse;
import com.Unicheck.attendance.tracker.network.SystemConfigResponse;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdminCourseDetailActivity extends BaseActivity {

    private String courseId, courseName, teacherId;
    private TextView tvCount;
    private RecyclerView recycler;
    private AdminStudentAdapter adapter;
    private final List<AdminStudentRow> rows = new ArrayList<>();

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_admin_course_detail);
        setupInsets(findViewById(android.R.id.content));

        courseId = getIntent().getStringExtra("course_id");
        courseName = getIntent().getStringExtra("course_name");
        teacherId = getIntent().getStringExtra("teacher_id");
        if (courseId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(courseName != null ? courseName : "Course");
        }

        tvCount = findViewById(R.id.tvCount);
        recycler = findViewById(R.id.recyclerStudents);
        adapter = new AdminStudentAdapter(rows);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        loadThresholdsThenRoster();
    }

    private void loadThresholdsThenRoster() {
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
                loadRoster();
            }
            @Override public void onFailure(Call<List<SystemConfigResponse>> call, Throwable t) { loadRoster(); }
        });
    }

    private void loadRoster() {
        // getAllVisibleStudents() is RLS-scoped to everything an admin can
        // see (003_roles_and_academic_system.sql "students_select_admin");
        // filtered client-side down to this one course, same pattern as
        // AdminTeacherCoursesActivity filtering classes down to one teacher.
        ApiClient.getApi(this).getAllVisibleStudents().enqueue(new Callback<List<StudentResponse>>() {
            @Override public void onResponse(Call<List<StudentResponse>> call, Response<List<StudentResponse>> studentResp) {
                List<StudentResponse> courseStudents = new ArrayList<>();
                if (studentResp.isSuccessful() && studentResp.body() != null) {
                    for (StudentResponse s : studentResp.body()) {
                        if (courseId.equals(s.getClassId())) courseStudents.add(s);
                    }
                }
                if (courseStudents.isEmpty() || teacherId == null) {
                    buildRows(courseStudents, new HashMap<>());
                    return;
                }
                ApiClient.getApi(AdminCourseDetailActivity.this)
                    .getAttendanceByOwner("eq." + teacherId)
                    .enqueue(new Callback<List<AttendanceResponse>>() {
                        @Override public void onResponse(Call<List<AttendanceResponse>> call, Response<List<AttendanceResponse>> resp) {
                            Map<String, int[]> byStudent = new HashMap<>();
                            if (resp.isSuccessful() && resp.body() != null) {
                                for (AttendanceResponse a : resp.body()) {
                                    if (!courseId.equals(a.getClassId())) continue; // this teacher's OTHER courses don't belong here
                                    int[] counts = byStudent.computeIfAbsent(a.getStudentId(), k -> new int[2]);
                                    counts[1]++;
                                    if ("present".equals(a.getStatus())) counts[0]++;
                                }
                            }
                            buildRows(courseStudents, byStudent);
                        }
                        @Override public void onFailure(Call<List<AttendanceResponse>> call, Throwable t) {
                            buildRows(courseStudents, new HashMap<>());
                        }
                    });
            }
            @Override public void onFailure(Call<List<StudentResponse>> call, Throwable t) {
                Toast.makeText(AdminCourseDetailActivity.this, "Couldn't load roster: " + t.getMessage(), Toast.LENGTH_LONG).show();
                render();
            }
        });
    }

    private void buildRows(List<StudentResponse> students, Map<String, int[]> byStudent) {
        rows.clear();
        for (StudentResponse s : students) {
            AdminStudentRow row = new AdminStudentRow();
            row.studentRowId = s.getId();
            row.studentName = s.getStudentName();
            row.studentIdNumber = s.getStudentIdNumber();
            int[] counts = byStudent.get(s.getId());
            row.present = counts != null ? counts[0] : 0;
            row.total = counts != null ? counts[1] : 0;
            rows.add(row);
        }
        render();
    }

    private void render() {
        adapter.notifyDataSetChanged();
        tvCount.setText(rows.size() + (rows.size() == 1 ? " student" : " students"));
        boolean empty = rows.isEmpty();
        findViewById(R.id.tvEmptyState).setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        recycler.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    @Override public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
