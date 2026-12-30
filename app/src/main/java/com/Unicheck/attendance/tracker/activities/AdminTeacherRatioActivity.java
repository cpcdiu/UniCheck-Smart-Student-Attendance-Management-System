package com.Unicheck.attendance.tracker.activities;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.AdminRatioAdapter;
import com.Unicheck.attendance.tracker.models.AdminClassRatioSummary;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.AttendanceResponse;
import com.Unicheck.attendance.tracker.network.ClassResponse;
import com.Unicheck.attendance.tracker.network.StudentResponse;
import com.Unicheck.attendance.tracker.network.SystemConfigResponse;
import com.Unicheck.attendance.tracker.utils.AttendanceCalculator;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class AdminTeacherRatioActivity extends BaseActivity {

    private String teacherId, teacherName;
    private String selectedDate;
    private TextView tvDate, tvCount, tvEmptyState;
    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView recycler;
    private AdminRatioAdapter adapter;
    private final List<AdminClassRatioSummary> summaries = new ArrayList<>();
    
    private double warningThreshold = 75.0;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_admin_teacher_ratio);
        setupInsets(findViewById(android.R.id.content));

        teacherId = getIntent().getStringExtra("teacher_id");
        teacherName = getIntent().getStringExtra("teacher_name");
        if (teacherId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(teacherName + "'s Ratios");
        }

        tvDate = findViewById(R.id.tvSelectedDate);
        tvCount = findViewById(R.id.tvCount);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        swipeRefresh = findViewById(R.id.swipeRefresh);
        recycler = findViewById(R.id.recyclerRatios);

        selectedDate = DateUtils.getCurrentDate();
        tvDate.setText(DateUtils.toDisplayDate(selectedDate));

        adapter = new AdminRatioAdapter(summaries);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        findViewById(R.id.btnPickDate).setOnClickListener(v -> showDatePicker());
        swipeRefresh.setOnRefreshListener(this::loadData);
        swipeRefresh.setColorSchemeResources(R.color.primary);
        swipeRefresh.setProgressBackgroundColorSchemeResource(R.color.surface);

        loadThresholdsThenData();
    }

    private void showDatePicker() {
        Calendar c = Calendar.getInstance();
        new DatePickerDialog(this, (v, y, m, d) -> {
            selectedDate = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d);
            tvDate.setText(DateUtils.toDisplayDate(selectedDate));
            loadData();
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadThresholdsThenData() {
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        ApiClient.getApi(this).getSystemConfig().enqueue(new Callback<List<SystemConfigResponse>>() {
            @Override public void onResponse(Call<List<SystemConfigResponse>> call, Response<List<SystemConfigResponse>> resp) {
                if (resp.isSuccessful() && resp.body() != null && !resp.body().isEmpty()) {
                    warningThreshold = resp.body().get(0).getWarningThreshold();
                }
                loadData();
            }
            @Override public void onFailure(Call<List<SystemConfigResponse>> call, Throwable t) { loadData(); }
        });
    }

    private void loadData() {
        if (!NetworkUtils.isConnected(this)) {
            swipeRefresh.setRefreshing(false);
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        swipeRefresh.setRefreshing(true);
        
        // Step 1: Get all classes for this teacher
        ApiClient.getApi(this).getMyClasses().enqueue(new Callback<List<ClassResponse>>() {
            @Override public void onResponse(Call<List<ClassResponse>> call, Response<List<ClassResponse>> resp) {
                List<ClassResponse> teacherClasses = new ArrayList<>();
                if (resp.isSuccessful() && resp.body() != null) {
                    for (ClassResponse c : resp.body()) {
                        if (teacherId.equals(c.getOwnerId())) teacherClasses.add(c);
                    }
                }
                if (teacherClasses.isEmpty()) {
                    summaries.clear();
                    render();
                    return;
                }
                loadStudentsAndAttendance(teacherClasses);
            }
            @Override public void onFailure(Call<List<ClassResponse>> call, Throwable t) {
                swipeRefresh.setRefreshing(false);
                Toast.makeText(AdminTeacherRatioActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void loadStudentsAndAttendance(List<ClassResponse> teacherClasses) {
        // Step 2: Get all students visible to admin (to count enrollment)
        ApiClient.getApi(this).getAllVisibleStudents().enqueue(new Callback<List<StudentResponse>>() {
            @Override public void onResponse(Call<List<StudentResponse>> call, Response<List<StudentResponse>> studentResp) {
                Map<String, Integer> enrollmentByClass = new HashMap<>();
                if (studentResp.isSuccessful() && studentResp.body() != null) {
                    for (StudentResponse s : studentResp.body()) {
                        enrollmentByClass.merge(s.getClassId(), 1, Integer::sum);
                    }
                }

                // Step 3: Get attendance for the selected date for this teacher
                ApiClient.getApi(AdminTeacherRatioActivity.this)
                    .getAttendanceByOwner("eq." + teacherId)
                    .enqueue(new Callback<List<AttendanceResponse>>() {
                        @Override public void onResponse(Call<List<AttendanceResponse>> attCall, Response<List<AttendanceResponse>> attResp) {
                            Map<String, Integer> presentByClass = new HashMap<>();
                            if (attResp.isSuccessful() && attResp.body() != null) {
                                for (AttendanceResponse a : attResp.body()) {
                                    if (selectedDate.equals(a.getDate()) && "present".equals(a.getStatus())) {
                                        presentByClass.merge(a.getClassId(), 1, Integer::sum);
                                    }
                                }
                            }
                            buildSummaries(teacherClasses, enrollmentByClass, presentByClass);
                        }
                        @Override public void onFailure(Call<List<AttendanceResponse>> call, Throwable t) {
                            buildSummaries(teacherClasses, enrollmentByClass, new HashMap<>());
                        }
                    });
            }
            @Override public void onFailure(Call<List<StudentResponse>> call, Throwable t) {
                swipeRefresh.setRefreshing(false);
                Toast.makeText(AdminTeacherRatioActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void buildSummaries(List<ClassResponse> teacherClasses, Map<String, Integer> enrollment, Map<String, Integer> present) {
        summaries.clear();
        for (ClassResponse c : teacherClasses) {
            AdminClassRatioSummary s = new AdminClassRatioSummary();
            s.classId = c.getId();
            s.className = c.getClassName();
            s.section = c.getSection();
            s.totalEnrolled = enrollment.getOrDefault(c.getId(), 0);
            s.presentCount = present.getOrDefault(c.getId(), 0);
            s.ratio = AttendanceCalculator.percentage(s.presentCount, s.totalEnrolled);
            s.isLow = s.totalEnrolled > 0 && s.ratio < warningThreshold;
            summaries.add(s);
        }
        render();
    }

    private void render() {
        swipeRefresh.setRefreshing(false);
        adapter.notifyDataSetChanged();
        tvCount.setText(summaries.size() + (summaries.size() == 1 ? " class" : " classes"));
        boolean empty = summaries.isEmpty();
        tvEmptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override public boolean onSupportNavigateUp() {
        finish();
        return true;
    }
}
