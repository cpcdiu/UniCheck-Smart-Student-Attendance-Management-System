// ===============================
// FILE: AddStudentActivity.java
// PURPOSE: Add a single student (auto-formatted ID, ###-##-###) OR bulk
//          import a whole roster from a teacher-picked Excel (.xlsx) or
//          CSV file — column A = student ID, column B = student name.
//
// BULK IMPORT FLOW: tap "Import from Excel / CSV" -> Android's system file
// picker (Storage Access Framework, via ActivityResultContracts.GetContent)
// opens -> SpreadsheetImportUtil reads the picked file off-thread -> a
// confirmation dialog summarizes what will be added / skipped -> confirming
// inserts everything in one SQLite transaction. Duplicate IDs (already in
// this class, or repeated within the file itself) are silently skipped and
// counted, never overwritten — importing the same roster twice is always
// safe and never clobbers existing students or their attendance history.
// ===============================
package com.Unicheck.attendance.tracker.activities;

import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.widget.Button;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.Student;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.SpreadsheetImportUtil;
import com.Unicheck.attendance.tracker.utils.UuidUtils;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AddStudentActivity extends BaseActivity {

    private String classId;
    private TextInputEditText etName, etStudentId;
    private DatabaseHelper db;
    private boolean isFormatting = false;

    /** Registered in onCreate (required — must happen before STARTED) rather than inline at the click site. */
    private ActivityResultLauncher<String> filePickerLauncher;

    @Override
    protected boolean isStatusBarLight() {
        return false;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_add_student);
        setupInsets(findViewById(android.R.id.content));

        classId = getIntent().getStringExtra("class_id");
        if (classId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle("Add Student");
        }

        db = new DatabaseHelper(this);
        etName = findViewById(R.id.etStudentName);
        etStudentId = findViewById(R.id.etStudentId);

        // Limit to 10 chars (###-##-###)
        etStudentId.setFilters(new InputFilter[]{new InputFilter.LengthFilter(10)});

        // Auto-format ###-##-### as user types
        etStudentId.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void afterTextChanged(Editable s) {
                if (isFormatting) return;
                isFormatting = true;
                String digits = s.toString().replaceAll("[^0-9]", "");
                if (digits.length() > 8) digits = digits.substring(0, 8);
                StringBuilder fmt = new StringBuilder();
                for (int i = 0; i < digits.length(); i++) {
                    if (i == 3 || i == 5) fmt.append('-');
                    fmt.append(digits.charAt(i));
                }
                String result = fmt.toString();
                if (!result.equals(s.toString())) {
                    s.replace(0, s.length(), result);
                }
                isFormatting = false;
            }
            @Override public void onTextChanged(CharSequence s, int st, int b2, int c) {}
        });

        Button btnSave = findViewById(R.id.btnSaveStudent);
        btnSave.setOnClickListener(v -> saveStudent());

        // Registering the SAF picker contract must happen unconditionally in
        // onCreate (before the activity reaches STARTED) — registering it
        // lazily inside the button's click listener throws
        // IllegalStateException at runtime.
        filePickerLauncher = registerForActivityResult(
                new ActivityResultContracts.GetContent(),
                uri -> { if (uri != null) handlePickedFile(uri); }
        );

        MaterialButton btnImport = findViewById(R.id.btnImportFile);
        btnImport.setOnClickListener(v ->
                // "*/*" (not a specific MIME type) because many Android file
                // managers/cloud providers report .xlsx and .csv under
                // inconsistent or generic MIME types (e.g. some report .xlsx
                // as application/octet-stream) — SpreadsheetImportUtil
                // detects the real format from the file's bytes instead of
                // trusting the MIME type, so a permissive picker here is safe.
                filePickerLauncher.launch("*/*")
        );
    }

    private void saveStudent() {
        String name = etName.getText().toString().trim();
        String sid  = etStudentId.getText().toString().trim();

        if (TextUtils.isEmpty(name)) { etName.setError("Enter student name"); return; }
        if (!sid.matches("\\d{3}-\\d{2}-\\d{3}")) {
            etStudentId.setError("Format must be ###-##-### (e.g. 241-15-999)");
            return;
        }
        // Per-class uniqueness check (same ID can exist in a DIFFERENT class,
        // by design — see DatabaseHelper UNIQUE(class_id, student_number)).
        if (db.studentIdExistsInClass(classId, sid)) {
            etStudentId.setError("This ID is already used in this class");
            return;
        }

        Student s = new Student();
        s.setId(UuidUtils.generate()); // stable id, usable offline, syncs as-is later
        s.setStudentName(name);
        s.setStudentIdNumber(sid);
        s.setClassId(classId);
        s.setCreatedAt(DateUtils.getCurrentDateTime());
        s.setUploaded(false);

        db.insertStudent(s);
        Toast.makeText(this, "Student added!", Toast.LENGTH_SHORT).show();
        etName.setText(""); etStudentId.setText(""); etName.requestFocus();
    }

    // ══════════════════════════════════════════════════════════════
    // BULK IMPORT (Excel / CSV)
    // ══════════════════════════════════════════════════════════════

    private void handlePickedFile(Uri uri) {
        android.app.ProgressDialog pd = new android.app.ProgressDialog(this);
        pd.setMessage("Reading file…");
        pd.setCancelable(false);
        pd.show();

        // File parsing (zip/XML walking for .xlsx) is I/O + CPU work that
        // must not run on the main thread — a large roster could visibly
        // freeze the UI and trip Android's ANR watchdog. Plain Thread +
        // runOnUiThread keeps this dependency-free, matching the rest of
        // the codebase's simple style (no RxJava/coroutines/WorkManager).
        new Thread(() -> {
            SpreadsheetImportUtil.ImportResult result = null;
            String errorMessage = null;
            try {
                result = SpreadsheetImportUtil.importFromUri(AddStudentActivity.this, uri);
            } catch (SpreadsheetImportUtil.ImportException e) {
                errorMessage = e.getMessage();
            } catch (Exception e) {
                errorMessage = "Unexpected error reading the file: " + e.getMessage();
            }

            SpreadsheetImportUtil.ImportResult finalResult = result;
            String finalError = errorMessage;
            runOnUiThread(() -> {
                // Guard against the activity having been destroyed while the
                // background read was in flight (e.g. teacher backed out or
                // rotated the device) — showing a dialog against a dead
                // Activity context throws WindowManager.BadTokenException.
                if (isFinishing() || isDestroyed()) return;
                pd.dismiss();
                if (finalError != null) {
                    new AlertDialog.Builder(AddStudentActivity.this)
                        .setTitle("Couldn't import file")
                        .setMessage(finalError)
                        .setPositiveButton("OK", null)
                        .show();
                    return;
                }
                showImportPreview(finalResult);
            });
        }).start();
    }

    /**
     * Cross-checks the parsed rows against the CURRENT roster (fetched once)
     * and against duplicates WITHIN the file itself, then shows a summary
     * dialog before touching the database. Nothing is written until the
     * teacher confirms.
     */
    private void showImportPreview(SpreadsheetImportUtil.ImportResult result) {
        if (result.rows.isEmpty() && result.skipped.isEmpty()) {
            new AlertDialog.Builder(this)
                .setTitle("Nothing to import")
                .setMessage("That file doesn't contain any rows. Make sure column A has the student ID and column B has the student name.")
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        Set<String> existingIds = db.getStudentIdNumbersInClass(classId);
        Set<String> seenInFile = new HashSet<>();
        List<Student> toInsert = new ArrayList<>();
        int duplicateExisting = 0;
        int duplicateInFile = 0;

        for (SpreadsheetImportUtil.ImportedRow row : result.rows) {
            if (existingIds.contains(row.studentId)) { duplicateExisting++; continue; }
            if (!seenInFile.add(row.studentId)) { duplicateInFile++; continue; }

            Student s = new Student();
            s.setId(UuidUtils.generate());
            s.setStudentName(row.name);
            s.setStudentIdNumber(row.studentId);
            s.setClassId(classId);
            s.setCreatedAt(DateUtils.getCurrentDateTime());
            s.setUploaded(false);
            toInsert.add(s);
        }

        StringBuilder msg = new StringBuilder();
        msg.append(toInsert.size()).append(toInsert.size() == 1 ? " student will be added.\n" : " students will be added.\n");
        if (duplicateExisting > 0) {
            msg.append("\n").append(duplicateExisting).append(" skipped — already in this class.");
        }
        if (duplicateInFile > 0) {
            msg.append("\n").append(duplicateInFile).append(" skipped — repeated more than once in the file.");
        }
        if (!result.skipped.isEmpty()) {
            msg.append("\n").append(result.skipped.size()).append(" row(s) skipped — invalid data:");
            int shown = 0;
            for (SpreadsheetImportUtil.SkippedRow sk : result.skipped) {
                if (shown >= 5) { msg.append("\n  …and ").append(result.skipped.size() - shown).append(" more"); break; }
                msg.append("\n  • Row ").append(sk.rowNumber).append(": ").append(sk.reason);
                shown++;
            }
        }

        if (toInsert.isEmpty()) {
            new AlertDialog.Builder(this)
                .setTitle("Nothing new to add")
                .setMessage(msg.toString())
                .setPositiveButton("OK", null)
                .show();
            return;
        }

        new AlertDialog.Builder(this)
            .setTitle("Import " + toInsert.size() + (toInsert.size() == 1 ? " student?" : " students?"))
            .setMessage(msg.toString())
            .setPositiveButton("Import", (d, w) -> performImport(toInsert))
            .setNegativeButton("Cancel", null)
            .show();
    }

    private void performImport(List<Student> toInsert) {
        db.insertStudentsBatch(toInsert);
        Toast.makeText(this,
                toInsert.size() + (toInsert.size() == 1 ? " student imported!" : " students imported!"),
                Toast.LENGTH_SHORT).show();
    }

    @Override public boolean onSupportNavigateUp() { finish(); return true; }
}
