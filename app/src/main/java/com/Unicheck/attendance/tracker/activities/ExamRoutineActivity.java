// ===============================
// FILE: ExamRoutineActivity.java
// PURPOSE: Admin schedules exams (quiz/midterm/final/test) per course.
//          Room double-booking on a given date is enforced by the
//          DATABASE (exams_no_room_overlap EXCLUDE constraint, see
//          supabase/003_roles_and_academic_system.sql) — same pattern as
//          RoutineManagementActivity: submit and surface whatever
//          PostgrestErrorParser returns, no client-side overlap math.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.DatePickerDialog;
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
import com.Unicheck.attendance.tracker.adapters.ExamAdapter;
import com.Unicheck.attendance.tracker.network.ApiClient;
import com.Unicheck.attendance.tracker.network.ClassResponse;
import com.Unicheck.attendance.tracker.network.ExamRequest;
import com.Unicheck.attendance.tracker.network.ExamResponse;
import com.Unicheck.attendance.tracker.network.PostgrestErrorParser;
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

public class ExamRoutineActivity extends BaseActivity {

    private static final String[] EXAM_TYPES = {"quiz", "midterm", "final", "test"};

    private SessionManager session;
    private Spinner spinnerCourse, spinnerExamType;
    private MaterialButton btnDate, btnStartTime, btnEndTime;
    private TextInputEditText etRoom;
    private TextView tvCount, tvEmptyState;
    private RecyclerView recycler;
    private ExamAdapter adapter;

    private final List<ClassResponse> allCourses = new ArrayList<>();
    private final Map<String, String> courseNameById = new HashMap<>();
    private final List<ExamResponse> exams = new ArrayList<>();

    private int examYear, examMonth, examDay; // Calendar.MONTH is 0-based
    private int startHour = 10, startMinute = 0, endHour = 12, endMinute = 0;
    private boolean dateChosen = false;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_exam_routine);
        setupInsets(findViewById(android.R.id.content));
        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Exam Routine");
        }

        session = new SessionManager(this);
        spinnerCourse = findViewById(R.id.spinnerCourse);
        spinnerExamType = findViewById(R.id.spinnerExamType);
        btnDate = findViewById(R.id.btnDate);
        btnStartTime = findViewById(R.id.btnStartTime);
        btnEndTime = findViewById(R.id.btnEndTime);
        etRoom = findViewById(R.id.etRoom);
        tvCount = findViewById(R.id.tvCount);
        tvEmptyState = findViewById(R.id.tvEmptyState);
        recycler = findViewById(R.id.recyclerExams);

        Calendar today = Calendar.getInstance();
        examYear = today.get(Calendar.YEAR); examMonth = today.get(Calendar.MONTH); examDay = today.get(Calendar.DAY_OF_MONTH);

        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, capitalizeAll(EXAM_TYPES));
        spinnerExamType.setAdapter(typeAdapter);

        adapter = new ExamAdapter(exams, courseNameById, this::confirmDelete);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        updateTimeButtonLabels();
        btnDate.setOnClickListener(v -> pickDate());
        btnStartTime.setOnClickListener(v -> pickTime(true));
        btnEndTime.setOnClickListener(v -> pickTime(false));
        findViewById(R.id.btnAddExam).setOnClickListener(v -> attemptAddExam());
    }

    @Override protected void onResume() {
        super.onResume();
        loadCoursesThenExams();
    }

    private void loadCoursesThenExams() {
        if (!NetworkUtils.isConnected(this)) {
            Toast.makeText(this, "Internet required.", Toast.LENGTH_SHORT).show();
            return;
        }
        ApiClient.getApi(this).getMyClasses().enqueue(new Callback<List<ClassResponse>>() {
            @Override public void onResponse(Call<List<ClassResponse>> call, Response<List<ClassResponse>> resp) {
                allCourses.clear();
                courseNameById.clear();
                if (resp.isSuccessful() && resp.body() != null) {
                    allCourses.addAll(resp.body());
                    for (ClassResponse c : resp.body()) courseNameById.put(c.getId(), c.getClassName());
                }
                populateCourseSpinner();
                loadExams();
            }
            @Override public void onFailure(Call<List<ClassResponse>> call, Throwable t) {
                Toast.makeText(ExamRoutineActivity.this, "Couldn't load courses: " + t.getMessage(), Toast.LENGTH_LONG).show();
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

    private void loadExams() {
        ApiClient.getApi(this).getAllVisibleExams().enqueue(new Callback<List<ExamResponse>>() {
            @Override public void onResponse(Call<List<ExamResponse>> call, Response<List<ExamResponse>> resp) {
                exams.clear();
                if (resp.isSuccessful() && resp.body() != null) exams.addAll(resp.body());
                adapter.notifyDataSetChanged();
                render();
            }
            @Override public void onFailure(Call<List<ExamResponse>> call, Throwable t) {
                Toast.makeText(ExamRoutineActivity.this, "Couldn't load exams: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void render() {
        tvCount.setText(exams.size() + (exams.size() == 1 ? " exam scheduled" : " exams scheduled"));
        boolean empty = exams.isEmpty();
        tvEmptyState.setVisibility(empty ? android.view.View.VISIBLE : android.view.View.GONE);
        recycler.setVisibility(empty ? android.view.View.GONE : android.view.View.VISIBLE);
    }

    private void pickDate() {
        new DatePickerDialog(this, (view, year, month, dayOfMonth) -> {
            examYear = year; examMonth = month; examDay = dayOfMonth;
            dateChosen = true;
            btnDate.setText(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth));
        }, examYear, examMonth, examDay).show();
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

    private void attemptAddExam() {
        if (allCourses.isEmpty()) {
            Toast.makeText(this, "Create a course first (as a teacher) before scheduling an exam.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!dateChosen) {
            Toast.makeText(this, "Pick a date for the exam.", Toast.LENGTH_SHORT).show();
            return;
        }
        int courseIdx = spinnerCourse.getSelectedItemPosition();
        if (courseIdx < 0 || courseIdx >= allCourses.size()) return;
        ClassResponse course = allCourses.get(courseIdx);
        String examType = EXAM_TYPES[spinnerExamType.getSelectedItemPosition()];

        int startTotalMin = startHour * 60 + startMinute;
        int endTotalMin = endHour * 60 + endMinute;
        if (endTotalMin <= startTotalMin) {
            Toast.makeText(this, "End time must be after start time.", Toast.LENGTH_SHORT).show();
            return;
        }

        String room = etRoom.getText().toString().trim();
        String examDate = String.format(Locale.US, "%04d-%02d-%02d", examYear, examMonth + 1, examDay);
        String startTime = String.format(Locale.US, "%02d:%02d", startHour, startMinute);
        String endTime = String.format(Locale.US, "%02d:%02d", endHour, endMinute);

        ExamRequest req = new ExamRequest(
            course.getId(), course.getOwnerId(), examType, examDate, startTime, endTime,
            TextUtils.isEmpty(room) ? null : room, session.getUserId());

        ApiClient.getApi(this).createExam(req).enqueue(new Callback<Void>() {
            @Override public void onResponse(Call<Void> call, Response<Void> resp) {
                if (resp.isSuccessful()) {
                    Toast.makeText(ExamRoutineActivity.this, "Exam scheduled.", Toast.LENGTH_SHORT).show();
                    etRoom.setText("");
                    loadExams();
                } else {
                    String msg = PostgrestErrorParser.parse(resp, "schedule this exam");
                    new AlertDialog.Builder(ExamRoutineActivity.this)
                        .setTitle("Couldn't schedule")
                        .setMessage(msg)
                        .setPositiveButton("OK", null)
                        .show();
                }
            }
            @Override public void onFailure(Call<Void> call, Throwable t) {
                Toast.makeText(ExamRoutineActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private void confirmDelete(ExamResponse e) {
        String courseName = courseNameById.getOrDefault(e.getCourseId(), "this course");
        new AlertDialog.Builder(this)
            .setTitle("Remove exam?")
            .setMessage("Remove the " + courseName + " " + e.getExamType() + " on " + e.getExamDate() + "?")
            .setPositiveButton("Remove", (d, w) ->
                ApiClient.getApi(this).deleteExam("eq." + e.getId()).enqueue(new Callback<Void>() {
                    @Override public void onResponse(Call<Void> call, Response<Void> resp) { loadExams(); }
                    @Override public void onFailure(Call<Void> call, Throwable t) {
                        Toast.makeText(ExamRoutineActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private static List<String> capitalizeAll(String[] arr) {
        List<String> out = new ArrayList<>();
        for (String s : arr) out.add(Character.toUpperCase(s.charAt(0)) + s.substring(1));
        return out;
    }

    @Override public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == android.R.id.home) { finish(); return true; }
        return super.onOptionsItemSelected(item);
    }
    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
