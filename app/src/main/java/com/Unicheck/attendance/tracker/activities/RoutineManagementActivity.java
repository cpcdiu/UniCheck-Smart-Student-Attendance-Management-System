// ===============================
// FILE: RoutineManagementActivity.java
// PURPOSE: Admin creates weekly recurring class routine entries (course +
//          day + start/end time + optional room). Conflict detection
//          (teacher double-booked, room double-booked) is enforced by the
//          DATABASE (Postgres EXCLUDE constraints, see
//          supabase/003_roles_and_academic_system.sql) — this activity
//          submits the insert and surfaces whatever PostgrestErrorParser
//          returns; it does not attempt its own overlap math, so there is
//          exactly one source of truth for what counts as a conflict.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.RoutineAdapter;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.ClassResponse;
import com.Unicheck.attendance.tracker.network.PostgrestErrorParser;
import com.Unicheck.attendance.tracker.network.RoutineRequest;
import com.Unicheck.attendance.tracker.network.RoutineResponse;
import com.Unicheck.attendance.tracker.utils.NetworkUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class RoutineManagementActivity extends BaseActivity {

    private static final String[] DAY_NAMES = {"Sunday","Monday","Tuesday","Wednesday","Thursday","Friday","Saturday"};

    private SessionManager session;
    private Spinner spinnerCourse, spinnerDay;
    private MaterialButton btnStartTime, btnEndTime;
    private TextInputEditText etRoom;
    private TextView tvCount, tvEmptyState;
    private RecyclerView recycler;
    private RoutineAdapter adapter;

    private final List<ClassResponse> allCourses = new ArrayList<>();
    private final Map<String, String> courseNameById = new HashMap<>();
    private final List<RoutineResponse> routines = new ArrayList<>();
    private int startHour = 9, startMinute = 0, endHour = 10, endMinute = 0;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_routine_management);
        setupInsets(findViewById(android.R.id.content));
        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Routine Management");
        }

        session = new SessionManager(this);
        spinnerCourse = findViewById(R.id.spinnerCourse);
        spinnerDay = findViewById(R.id.spinnerDay);
        btnStartTime = findViewById(R.id.btnStartTime);
        btnEndTime = findViewById(R.id.btnEndTime);
        etRoom = findViewById(R.id.etRoom);
        tvCount = findViewById(R.id.tvCount);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        recycler = findViewById(R.id.recyclerRoutines);

        ArrayAdapter<String> dayAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, DAY_NAMES);
        spinnerDay.setAdapter(dayAdapter);

        adapter = new RoutineAdapter(routines, courseNameById, this::confirmDelete);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        updateTimeButtonLabels();
        btnStartTime.setOnClickListener(v -> pickTime(true));
        btnEndTime.setOnClickListener(v -> pickTime(false));
        findViewById(R.id.btnAddRoutine).setOnClickListener(v -> attemptAddRoutine());
    }

    @Override protected void onResume() {
        super.onResume();
        loadCoursesThenRoutines();
    }

    private void loadCoursesThenRoutines() {
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        // getMyClasses() returns every course system-wide for an admin —
        // see classes_select_admin RLS, same pattern used throughout the
        // admin screens (AdminDashboardActivity, AdminTeacherCoursesActivity).
        ApiClient.getApi(this).getMyClasses().enqueue(new Callback<List<ClassResponse>>() {
            @Override public void onResponse(Call<List<ClassResponse>> call, Response<List<ClassResponse>> resp) {
                allCourses.clear();
                courseNameById.clear();
                if (resp.isSuccessful() && resp.body() != null) {
                    allCourses.addAll(resp.body());
                    for (ClassResponse c : resp.body()) courseNameById.put(c.getId(), c.getClassName());
                }
                populateCourseSpinner();
                loadRoutines();
            }
            @Override public void onFailure(Call<List<ClassResponse>> call, Throwable t) {
                Toast.makeText(RoutineManagementActivity.this, "Couldn't load courses: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void populateCourseSpinner() {
        List<String> names = new ArrayList<>();
        for (ClassResponse c : allCourses) names.add(c.getClassName());
        if (names.isEmpty()) names.add("No courses exist yet");
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names);
        spinnerCourse.setAdapter(a);
    }

    private void loadRoutines() {
        ApiClient.getApi(this).getAllVisibleRoutines().enqueue(new Callback<List<RoutineResponse>>() {
            @Override public void onResponse(Call<List<RoutineResponse>> call, Response<List<RoutineResponse>> resp) {
                routines.clear();
                if (resp.isSuccessful() && resp.body() != null) routines.addAll(resp.body());
                adapter.notifyDataSetChanged();
                render();
            }
            @Override public void onFailure(Call<List<RoutineResponse>> call, Throwable t) {
                Toast.makeText(RoutineManagementActivity.this, "Couldn't load routines: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void render() {
        tvCount.setText(routines.size() + (routines.size() == 1 ? " routine entry" : " routine entries"));
        boolean empty = routines.isEmpty();
        tvEmptyState.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        recycler.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void pickTime(boolean isStart) {
        int h = isStart ? startHour : endHour, m = isStart ? startMinute : endMinute;
        new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            if (isStart) { startHour = hourOfDay; startMinute = minute; }
            else { endHour = hourOfDay; endMinute = minute; }
            updateTimeButtonLabels();
        }, h, m, false).show();
    }

    private void updateTimeButtonLabels() {
        btnStartTime.setText(String.format(Locale.US, "Start: %02d:%02d", startHour, startMinute));
        btnEndTime.setText(String.format(Locale.US, "End: %02d:%02d", endHour, endMinute));
    }

    private void attemptAddRoutine() {
        if (allCourses.isEmpty()) {
            Toast.makeText(this, "Create a course first (as a teacher) before scheduling a routine.", Toast.LENGTH_LONG).show();
            return;
        }
        int courseIdx = spinnerCourse.getSelectedItemPosition();
        if (courseIdx < 0 || courseIdx >= allCourses.size()) return;
        ClassResponse course = allCourses.get(courseIdx);
        int dayOfWeek = spinnerDay.getSelectedItemPosition();

        int startTotalMin = startHour * 60 + startMinute;
        int endTotalMin = endHour * 60 + endMinute;
        if (endTotalMin <= startTotalMin) {
            Toast.makeText(this, "End time must be after start time.", Toast.LENGTH_SHORT).show();
            return;
        }

        String room = etRoom.getText().toString().trim();
        String startTime = String.format(Locale.US, "%02d:%02d", startHour, startMinute);
        String endTime = String.format(Locale.US, "%02d:%02d", endHour, endMinute);

        RoutineRequest req = new RoutineRequest(
            course.getId(), course.getOwnerId(), dayOfWeek, startTime, endTime,
            TextUtils.isEmpty(room) ? null : room, session.getUserId());

        ApiClient.getApi(this).createRoutine(req).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                if (resp.isSuccessful()) {
                    Toast.makeText(RoutineManagementActivity.this, "Added to routine.", Toast.LENGTH_SHORT).show();
                    etRoom.setText("");
                    loadRoutines();
                } else {
                    String msg = PostgrestErrorParser.parse(resp, "add this routine entry");
                    new AlertDialog.Builder(RoutineManagementActivity.this)
                        .setTitle("Couldn't add")
                        .setMessage(msg)
                        .setPositiveButton("OK", null)
                        .show();
                }
            }
            @Override public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(RoutineManagementActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmDelete(RoutineResponse r) {
        String courseName = courseNameById.getOrDefault(r.getCourseId(), "this course");
        new AlertDialog.Builder(this)
            .setTitle("Remove routine entry?")
            .setMessage("Remove the " + courseName + " entry from the routine?")
            .setPositiveButton("Remove", (d, w) ->
                ApiClient.getApi(this).deleteRoutine("eq." + r.getId()).enqueue(new Callback<Void>() {
                    @Override public void onResponse(Call<Void> call, Response<Void> resp) { loadRoutines(); }
                    @Override public void onFailure(Call<Void> call, Throwable t) {
                        Toast.makeText(RoutineManagementActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }))
            .setNegativeButton("Cancel", null)
            .show();
    }

    @Override public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
