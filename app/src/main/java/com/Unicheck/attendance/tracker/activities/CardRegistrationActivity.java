package com.Unicheck.attendance.tracker.activities;

import android.database.sqlite.SQLiteConstraintException;
import android.os.Bundle;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.widget.Toolbar;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.Student;
import com.Unicheck.attendance.tracker.nfc.CardRegistry;
import com.Unicheck.attendance.tracker.nfc.NfcCapability;
import com.Unicheck.attendance.tracker.nfc.NfcReaderManager;
import com.Unicheck.attendance.tracker.nfc.UidCardAuthenticator;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Registers student NFC ID cards for one class (Phase 4).
 *
 * Flow: pick a student, then tap their card on the back of the phone. The
 * registration rules live in {@link CardRegistry}. This screen only handles
 * presentation and the NFC reader lifecycle.
 *
 * Intent extras: class_id (required), class_name (optional, for the title).
 *
 * SECURITY: the card id is a UID, which is not a secure credential. See
 * nfc/UidCardAuthenticator.java.
 */
public class CardRegistrationActivity extends BaseActivity {

    private static final long DUPLICATE_TAP_WINDOW_MS = 2000L;

    private DatabaseHelper db;
    private String classId;
    private final List<Student> students = new ArrayList<>();
    private Student selected;
    private TextView tvStatus, tvSelected;
    private ArrayAdapter<String> adapter;
    private NfcReaderManager reader;
    private String lastCardId;
    private long lastCardAt;

    @Override protected boolean isStatusBarLight() {
        return false; // dark primary toolbar, light icons (same as the dashboard)
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_card_registration);
        setupInsets(findViewById(android.R.id.content));

        classId = getIntent().getStringExtra("class_id");
        String className = getIntent().getStringExtra("class_name");
        if (classId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(getString(R.string.nfc_register_title));
        }

        tvStatus = findViewById(R.id.tvNfcStatus);
        tvSelected = findViewById(R.id.tvSelectedStudent);
        ListView list = findViewById(R.id.listStudents);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<>());
        list.setAdapter(adapter);
        list.setOnItemClickListener((AdapterView<?> p, android.view.View v, int pos, long id) -> selectStudent(pos));

        db = new DatabaseHelper(this);
        students.addAll(db.getStudentsByClass(classId));
        for (Student s : students) {
            adapter.add(s.getStudentName() + "  ·  " + s.getStudentIdNumber());
        }
        if (students.isEmpty()) {
            tvSelected.setText(R.string.nfc_no_students);
        }

        reader = new NfcReaderManager(this, new UidCardAuthenticator(), new NfcReaderManager.Listener() {
            @Override public void onCardRead(String cardId, String cardType) {
                handleCard(cardId, cardType);
            }
            @Override public void onUnsupportedTag() {
                tvStatus.setText(R.string.nfc_unsupported_tag);
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        switch (NfcCapability.check(this)) {
            case NOT_SUPPORTED:
                tvStatus.setText(R.string.nfc_not_supported);
                break;
            case DISABLED:
                tvStatus.setText(R.string.nfc_disabled);
                break;
            case AVAILABLE:
                if (selected == null) tvStatus.setText(R.string.nfc_pick_student);
                else tvStatus.setText(R.string.nfc_tap_card);
                reader.start();
                break;
        }
    }

    @Override protected void onPause() {
        reader.stop();
        super.onPause();
    }

    @Override public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void selectStudent(int pos) {
        if (pos < 0 || pos >= students.size()) return;
        selected = students.get(pos);
        tvSelected.setText(getString(R.string.nfc_selected_format, selected.getStudentName()));
        tvStatus.setText(reader.isAvailable() ? R.string.nfc_tap_card : R.string.nfc_disabled);
    }

    private void handleCard(String cardId, String cardType) {
        if (selected == null) {
            tvStatus.setText(R.string.nfc_pick_student);
            return;
        }
        long now = System.currentTimeMillis();
        if (cardId.equals(lastCardId) && now - lastCardAt < DUPLICATE_TAP_WINDOW_MS) {
            return; // same card held against the reader; ignore repeats
        }
        lastCardId = cardId;
        lastCardAt = now;

        CardRegistry registry = new CardRegistry(db);
        try {
            CardRegistry.Result r = registry.register(
                    selected.getId(), classId, cardId, cardType, Instant.now().toString());
            switch (r.outcome) {
                case REGISTERED:
                    String msg = getString(R.string.nfc_registered_format, selected.getStudentName());
                    if (r.replacedCardRowId != null) msg += " " + getString(R.string.nfc_previous_deactivated);
                    tvStatus.setText(msg);
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    break;
                case ALREADY_REGISTERED_TO_THIS_STUDENT:
                    tvStatus.setText(R.string.nfc_already_this_student);
                    break;
                case CARD_BELONGS_TO_ANOTHER_STUDENT:
                    tvStatus.setText(R.string.nfc_belongs_to_other);
                    break;
                case INVALID_CARD_ID:
                    tvStatus.setText(R.string.nfc_invalid_card);
                    break;
            }
        } catch (SQLiteConstraintException e) {
            // A concurrent write or an index violation. The transaction rolled back, so nothing changed.
            tvStatus.setText(R.string.nfc_conflict);
        }
    }
}
