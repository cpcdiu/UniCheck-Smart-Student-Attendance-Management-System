// ===============================
// FILE: AttendanceHistoryActivity.java
// PURPOSE: Date-picker → list of classes → tap for student details
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.HistoryClassAdapter;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.ClassModel;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class AttendanceHistoryActivity extends BaseActivity {

    private String selectedDate;
    private DatabaseHelper db;
    private SessionManager session;
    private TextView tvDate, tvEmpty;
    private RecyclerView rv;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_attendance_history);
        setupInsets(findViewById(android.R.id.content));

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Attendance History");
        }

        db = new DatabaseHelper(this);
        session = new SessionManager(this);
        selectedDate = DateUtils.getCurrentDate();

        tvDate  = findViewById(R.id.tvSelectedDate);
        tvEmpty = findViewById(R.id.tvEmpty);
        rv      = findViewById(R.id.recyclerHistoryClasses);
        rv.setLayoutManager(new LinearLayoutManager(this));

        Button btnChange = findViewById(R.id.btnPickDate);
        Button btnToday  = findViewById(R.id.btnToday);

        btnChange.setOnClickListener(v -> showDatePicker());
        btnToday.setOnClickListener(v -> loadDate(DateUtils.getCurrentDate()));

        loadDate(selectedDate);
    }

    private void showDatePicker() {
        Calendar c = Calendar.getInstance();
        new DatePickerDialog(this, (v, y, m, d) -> {
            loadDate(String.format(Locale.getDefault(), "%04d-%02d-%02d", y, m+1, d));
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void loadDate(String date) {
        selectedDate = date;
        tvDate.setText(DateUtils.toDisplayDate(date));

        String owner = session.getUserId();
        List<ClassModel> classes = db.getClassesForDate(owner, date);
        List<Integer> counts = new ArrayList<>();
        for (ClassModel cls : classes) counts.add(db.getMarkedCount(cls.getId(), date));

        if (classes.isEmpty()) {
            tvEmpty.setText("No attendance recorded for\n" + DateUtils.toDisplayDate(date));
        } else {
            tvEmpty.setText("");
        }

        rv.setAdapter(new HistoryClassAdapter(classes, counts, cls -> {
            Intent i = new Intent(this, DayClassDetailActivity.class);
            i.putExtra("class_id",   cls.getId());
            i.putExtra("class_name", cls.getDisplayName());
            i.putExtra("date",       selectedDate);
            startActivity(i);
        }));
    }

    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
