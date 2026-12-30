// ===============================
// FILE: DayClassDetailActivity.java
// PURPOSE: Shows every student's P/A status for a specific class+date
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.StudentDayStatusAdapter;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.StudentDayStatus;
import com.Unicheck.attendance.tracker.utils.DateUtils;

import java.util.List;

public class DayClassDetailActivity extends BaseActivity {

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_day_class_detail);
        setupInsets(findViewById(android.R.id.content));

        String classId    = getIntent().getStringExtra("class_id");
        String className = getIntent().getStringExtra("class_name");
        String date      = getIntent().getStringExtra("date");

        if (classId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(className);
        }

        TextView tvDate    = findViewById(R.id.tvDate);
        TextView tvStats   = findViewById(R.id.tvDayStats);
        RecyclerView rv    = findViewById(R.id.recyclerDayStatus);

        tvDate.setText(DateUtils.toDisplayDate(date));

        DatabaseHelper db = new DatabaseHelper(this);
        List<StudentDayStatus> list = db.getStudentDayStatus(classId, date);

        long present = 0, absent = 0;
        for (StudentDayStatus s : list) {
            if ("present".equals(s.getStatus())) present++;
            else if ("absent".equals(s.getStatus())) absent++;
        }
        tvStats.setText("✅ Present: " + present + "   ❌ Absent: " + absent + "   Total: " + list.size());

        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(new StudentDayStatusAdapter(list));
    }

    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
