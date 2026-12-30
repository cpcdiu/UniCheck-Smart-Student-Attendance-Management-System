// ===============================
// FILE: ClassDetailActivity.java
// PURPOSE: Student list with search, delete, class-level actions
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.adapters.StudentAdapter;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.Student;
import com.Unicheck.attendance.tracker.models.StudentAttendanceSummary;
import com.Unicheck.attendance.tracker.utils.PdfOpener;
import com.Unicheck.attendance.tracker.utils.PdfReportGenerator;
import com.Unicheck.attendance.tracker.utils.SessionManager;
import com.google.android.material.textfield.TextInputEditText;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ClassDetailActivity extends BaseActivity {

    private String classId;
    private String className;
    private DatabaseHelper db;
    private StudentAdapter adapter;
    private List<Student> studentList;
    private TextView tvCount;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_class_detail);
        setupInsets(findViewById(android.R.id.content));

        classId   = getIntent().getStringExtra("class_id");
        className = getIntent().getStringExtra("class_name");
        String sec = getIntent().getStringExtra("section");
        if (classId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(className + (sec!=null&&!sec.isEmpty()?" — "+sec:""));
        }

        db = new DatabaseHelper(this);
        studentList = new ArrayList<>();

        tvCount = findViewById(R.id.tvStudentCount);
        RecyclerView rv = findViewById(R.id.recyclerStudents);
        TextInputEditText etSearch = findViewById(R.id.etSearch);

        adapter = new StudentAdapter(studentList, (student, pos) -> confirmDeleteStudent(student, pos));
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);

        findViewById(R.id.btnAddStudent).setOnClickListener(v -> {
            Intent i = new Intent(this, AddStudentActivity.class);
            i.putExtra("class_id", classId);
            startActivity(i);
        });
        findViewById(R.id.btnMarkAttendance).setOnClickListener(v -> {
            Intent i = new Intent(this, MarkAttendanceActivity.class);
            i.putExtra("class_id", classId);
            i.putExtra("class_name", className);
            startActivity(i);
        });
        findViewById(R.id.btnRegisterCards).setOnClickListener(v -> {
            Intent i = new Intent(this, CardRegistrationActivity.class);
            i.putExtra("class_id", classId);
            i.putExtra("class_name", className);
            startActivity(i);
        });
        findViewById(R.id.btnNfcAttendance).setOnClickListener(v -> {
            Intent i = new Intent(this, NfcAttendanceActivity.class);
            i.putExtra("class_id", classId);
            i.putExtra("class_name", className);
            startActivity(i);
        });
        findViewById(R.id.btnViewSummary).setOnClickListener(v -> {
            Intent i = new Intent(this, StudentSummaryActivity.class);
            i.putExtra("class_id", classId);
            i.putExtra("class_name", className);
            startActivity(i);
        });

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int a,int b2,int c){}
            @Override public void afterTextChanged(Editable s){}
            @Override public void onTextChanged(CharSequence s,int a,int b2,int c){
                String q=s.toString().trim();
                if(q.isEmpty()) loadStudents();
                else { List<Student> r=db.searchStudents(classId,q); adapter.updateList(r); tvCount.setText(r.size()+" result(s)"); }
            }
        });
    }

    @Override protected void onResume() { super.onResume(); loadStudents(); }

    private void loadStudents() {
        studentList.clear();
        studentList.addAll(db.getStudentsByClass(classId));
        adapter.notifyDataSetChanged();
        tvCount.setText(studentList.size() + " student(s)");
    }

    private void confirmDeleteStudent(Student s, int pos) {
        new AlertDialog.Builder(this)
            .setTitle("Delete Student?")
            .setMessage("Remove \"" + s.getStudentName() + "\" (ID: " + s.getStudentIdNumber() + ") and all their attendance records?")
            .setPositiveButton("Delete", (d, w) -> {
                db.deleteStudent(s.getId(), classId);
                studentList.remove(pos);
                adapter.notifyItemRemoved(pos);
                tvCount.setText(studentList.size() + " student(s)");
                Toast.makeText(this, "Student removed.", Toast.LENGTH_SHORT).show();
            })
            .setNegativeButton("Cancel", null)
            .show();
    }

    @Override public boolean onCreateOptionsMenu(Menu m) {
        getMenuInflater().inflate(R.menu.menu_class, m); return true;
    }

    @Override public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        if (item.getItemId() == R.id.action_download_report) {
            generateClassReport();
            return true;
        }
        if (item.getItemId() == R.id.action_delete_class) {
            new AlertDialog.Builder(this)
                .setTitle("⚠ Delete Class?")
                .setMessage("This will permanently delete \"" + className + "\" along with ALL students and attendance records. This cannot be undone.")
                .setPositiveButton("Delete", (d, w) -> {
                    db.deleteClass(classId);
                    Toast.makeText(this, "Class deleted.", Toast.LENGTH_SHORT).show();
                    finish();
                })
                .setNegativeButton("Cancel", null)
                .show();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * Builds the whole-class attendance PDF (Feature 2). Students are
     * already returned by getAttendanceSummary() sorted ascending by
     * student ID (see DatabaseHelper), which is what "sorted by Student ID,
     * not alphabetically by name" requires. Runs the query + PdfDocument
     * work off the main thread since it touches SQLite and disk I/O; only
     * the resulting dialog/intent happens back on the UI thread.
     */
    private void generateClassReport() {
        if (studentList.isEmpty()) {
            new AlertDialog.Builder(this)
                .setTitle("No students yet")
                .setMessage("Add at least one student to this class before generating a report.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        ProgressDialog pd = new ProgressDialog(this);
        pd.setMessage("Generating report…");
        pd.setCancelable(false);
        pd.show();

        ExecutorService executor = Executors.newSingleThreadExecutor();
        Handler mainHandler = new Handler(Looper.getMainLooper());
        String teacherName = new SessionManager(this).getFullName();

        executor.execute(() -> {
            try {
                List<StudentAttendanceSummary> summaries = db.getAttendanceSummary(classId);
                int sessionCount = db.getSessionCountForClass(classId);

                PdfReportGenerator.ClassReportInput input = new PdfReportGenerator.ClassReportInput();
                input.className = className;
                input.section = getIntent().getStringExtra("section");
                input.teacherName = teacherName;
                input.totalSessions = sessionCount;
                input.students = summaries;

                File pdf = new PdfReportGenerator(this).generateClassReport(input);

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

    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
