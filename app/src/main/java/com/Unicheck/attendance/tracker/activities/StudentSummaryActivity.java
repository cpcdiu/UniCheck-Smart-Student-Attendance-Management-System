// ===============================
// FILE: StudentSummaryActivity.java
// PURPOSE: Per-student all-time attendance percentage for a class
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.ProgressDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.AttendanceHistoryAdapter;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.AttendanceRecord;
import com.Unicheck.attendance.tracker.models.StudentAttendanceSummary;
import com.Unicheck.attendance.tracker.utils.PdfOpener;
import com.Unicheck.attendance.tracker.utils.PdfReportGenerator;

import java.io.File;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class StudentSummaryActivity extends BaseActivity {
    private DatabaseHelper db;
    private String classId, className;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b){
        super.onCreate(b); setContentView(R.layout.activity_student_summary);
        setupInsets(findViewById(android.R.id.content));
        classId=getIntent().getStringExtra("class_id");
        className=getIntent().getStringExtra("class_name");
        if(classId==null){finish();return;}
        Toolbar tb=findViewById(R.id.toolbar); setSupportActionBar(tb);
        if(getSupportActionBar()!=null){getSupportActionBar().setDisplayHomeAsUpEnabled(true);getSupportActionBar().setTitle("Summary — "+className);}
        db=new DatabaseHelper(this);
        List<StudentAttendanceSummary> list=db.getAttendanceSummary(classId);
        TextView tvEmpty=findViewById(R.id.tvEmpty);
        if(list.isEmpty()) tvEmpty.setText("No attendance recorded yet.");
        else tvEmpty.setText("");
        RecyclerView rv=findViewById(R.id.recyclerHistory);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(new AttendanceHistoryAdapter(list, this::confirmAndGenerateStudentHistory));
    }
    @Override public boolean onSupportNavigateUp(){finish();return true;}

    /**
     * Feature 3 entry point: teacher tapped a student's summary card.
     * Confirms first (this is a background disk/network-adjacent action,
     * not a silent one), then builds that student's full chronological
     * attendance-history PDF off the main thread.
     */
    private void confirmAndGenerateStudentHistory(StudentAttendanceSummary s) {
        new AlertDialog.Builder(this)
            .setTitle("Download attendance history")
            .setMessage("Generate a PDF of " + s.getStudentName() + "'s complete attendance history for this class?")
            .setPositiveButton("Generate", (d, w) -> generateStudentHistoryPdf(s))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void generateStudentHistoryPdf(StudentAttendanceSummary s) {
        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Generating report…");
        pd.setCancelable(false);
        pd.show();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        Handler mainHandler = new Handler(Looper.getMainLooper());

        executor.execute(() -> {
            try {
                List<AttendanceRecord> records = db.getStudentAttendanceHistory(s.getStudentId(), classId);
                int sessionCount = db.getSessionCountForClass(classId);

                PdfReportGenerator.StudentHistoryInput input = new PdfReportGenerator.StudentHistoryInput();
                input.studentIdNumber = s.getRollNumber();
                input.studentName = s.getStudentName();
                input.className = className;
                input.totalSessions = sessionCount;
                input.attendedCount = s.getPresentDays();
                input.records = records;

                File pdf = new PdfReportGenerator(this).generateStudentHistoryReport(input);

                mainHandler.post(() -> {
                    pd.dismiss();
                    PdfOpener.openPdf(this, pdf);
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    pd.dismiss();
                    new AlertDialog.Builder(this)
                        .setTitle("Couldn't generate report")
                        .setMessage("Something went wrong while creating the PDF: " + e.getMessage())
                        .setPositiveButton("OK", null)
                        .show();
                });
            }
        });
    }
}
