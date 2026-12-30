package com.Unicheck.attendance.tracker.activities;

import android.database.sqlite.SQLiteConstraintException;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.widget.Toolbar;

import com.Unicheck.attendance.tracker.R;
import com.Unicheck.attendance.tracker.database.DatabaseHelper;
import com.Unicheck.attendance.tracker.models.Student;
import com.Unicheck.attendance.tracker.nfc.NfcCapability;
import com.Unicheck.attendance.tracker.nfc.NfcReaderManager;
import com.Unicheck.attendance.tracker.nfc.ScanLog;
import com.Unicheck.attendance.tracker.nfc.ScanProcessor;
import com.Unicheck.attendance.tracker.nfc.ScanSession;
import com.Unicheck.attendance.tracker.nfc.UidCardAuthenticator;
import com.Unicheck.attendance.tracker.utils.DateUtils;
import com.Unicheck.attendance.tracker.utils.SessionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * NFC attendance for one class (Phase 5).
 *
 * Flow: start a session for today, then students tap their cards. Each tap is
 * processed by {@link ScanProcessor}, which applies the rules and writes the
 * attendance row through the existing attendance path. Every outcome is shown
 * on screen and logged. End the session when the lesson is over.
 *
 * Session lifecycle: the reader runs only while the screen is in the foreground
 * and a session is open. A session that is still open stays open when the
 * screen closes. A stale session from an earlier date blocks a new one until
 * it is ended.
 *
 * Intent extras: class_id (required), class_name (optional, for the title).
 *
 * SECURITY: card taps are attendance evidence, not identity proof. See
 * nfc/UidCardAuthenticator.java.
 */
public class NfcAttendanceActivity extends BaseActivity {

    private static final long DUPLICATE_TAP_WINDOW_MS = 2000L;
    private static final int HISTORY_LIMIT = 20;

    private DatabaseHelper db;
    private SessionManager sessionManager;
    private String classId;
    private String ownerId;
    private String deviceId;
    private ScanSession session;               // open session in use, or null
    private final Map<String, String> studentNames = new HashMap<>();
    private final List<String> history = new ArrayList<>();
    private ArrayAdapter<String> historyAdapter;
    private NfcReaderManager reader;
    private TextView tvNfcStatus, tvSessionInfo, tvStats, tvLastScan;
    private Button btnStart, btnEnd;
    private String lastCardId;
    private long lastCardAt;

    @Override protected boolean isStatusBarLight() { return false; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_nfc_attendance);
        setupInsets(findViewById(android.R.id.content));

        classId = getIntent().getStringExtra("class_id");
        String className = getIntent().getStringExtra("class_name");
        if (classId == null) { finish(); return; }

        Toolbar tb = findViewById(R.id.toolbar);
        setSupportActionBar(tb);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setTitle(getString(R.string.nfc_att_title)
                    + (className != null ? " — " + className : ""));
        }

        sessionManager = new SessionManager(this);
        ownerId = sessionManager.getUserId();
        deviceId = Settings.Secure.getString(getContentResolver(), Settings.Secure.ANDROID_ID);
        db = new DatabaseHelper(this);

        tvNfcStatus = findViewById(R.id.tvNfcStatus);
        tvSessionInfo = findViewById(R.id.tvSessionInfo);
        tvStats = findViewById(R.id.tvStats);
        tvLastScan = findViewById(R.id.tvLastScan);
        btnStart = findViewById(R.id.btnStartSession);
        btnEnd = findViewById(R.id.btnEndSession);
        ListView list = findViewById(R.id.listScans);
        historyAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, history);
        list.setAdapter(historyAdapter);

        for (Student s : db.getStudentsByClass(classId)) {
            studentNames.put(s.getId(), s.getStudentName());
        }

        btnStart.setOnClickListener(v -> startSession());
        btnEnd.setOnClickListener(v -> endSession());

        reader = new NfcReaderManager(this, new UidCardAuthenticator(), new NfcReaderManager.Listener() {
            @Override public void onCardRead(String cardId, String cardType) { handleCard(cardId); }
            @Override public void onUnsupportedTag() {
                tvLastScan.setText(R.string.nfc_att_invalid);
            }
        });

        session = db.findOpenSessionForClass(classId);
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        if (NfcCapability.check(this) != NfcCapability.Status.AVAILABLE) {
            tvNfcStatus.setText(R.string.nfc_att_fallback);
            return;
        }
        if (session != null && session.open) {
            tvNfcStatus.setText(R.string.nfc_att_tap);
            reader.start();
        }
        refresh();
    }

    @Override protected void onPause() {
        reader.stop();
        super.onPause();
    }

    @Override public boolean onSupportNavigateUp() {
        finish();
        return true;
    }

    private void startSession() {
        if (session != null && session.open) return;

        ScanSession existing = db.findOpenSessionForClass(classId);
        if (existing != null) {
            if (!existing.ownerId.equals(ownerId)) {
                tvNfcStatus.setText(R.string.nfc_att_other_teacher);
                return;
            }
            if (!DateUtils.getCurrentDate().equals(existing.date)) {
                tvNfcStatus.setText(getString(R.string.nfc_att_stale, existing.date));
                return;
            }
            session = existing;
        } else {
            try {
                session = db.createSession(UUID.randomUUID().toString(), classId, ownerId,
                        DateUtils.getCurrentDate(), DateUtils.getCurrentDateTime());
            } catch (SQLiteConstraintException e) {
                // Another open session was created concurrently. Pick it up and check it.
                session = db.findOpenSessionForClass(classId);
                if (session == null) return;
            }
        }
        lastCardId = null;
        tvNfcStatus.setText(R.string.nfc_att_tap);
        if (reader.isAvailable()) reader.start();
        refresh();
    }

    private void endSession() {
        if (session == null) return;
        reader.stop();
        db.closeSession(session.id, DateUtils.getCurrentDateTime());
        session = null;
        tvNfcStatus.setText(R.string.nfc_att_no_session);
        refresh();
    }

    private void handleCard(String cardId) {
        if (session == null || !session.open) {
            tvNfcStatus.setText(R.string.nfc_att_no_session);
            return;
        }
        long now = System.currentTimeMillis();
        if (cardId.equals(lastCardId) && now - lastCardAt < DUPLICATE_TAP_WINDOW_MS) return;
        lastCardId = cardId;
        lastCardAt = now;

        ScanProcessor.Result r = new ScanProcessor(db).process(
                session.id, ownerId, cardId, deviceId, DateUtils.getCurrentDateTime());
        String name = r.studentId != null ? studentNames.get(r.studentId) : null;
        switch (r.outcome) {
            case RECORDED:
                tvLastScan.setText(getString(R.string.nfc_att_recorded_format, name));
                break;
            case ALREADY_RECORDED:
                tvLastScan.setText(getString(R.string.nfc_att_duplicate_format, name));
                break;
            case UNKNOWN_CARD:
                tvLastScan.setText(R.string.nfc_att_unknown);
                break;
            case STUDENT_NOT_IN_CLASS:
                tvLastScan.setText(R.string.nfc_att_not_in_class);
                break;
            case SESSION_CLOSED:
                tvLastScan.setText(R.string.nfc_att_closed);
                session = null;
                reader.stop();
                break;
            case NOT_YOUR_SESSION:
                tvLastScan.setText(R.string.nfc_att_not_yours);
                break;
            case SESSION_NOT_FOUND:
                tvLastScan.setText(R.string.nfc_att_not_found);
                break;
            case INVALID_CARD:
                tvLastScan.setText(R.string.nfc_att_invalid);
                break;
        }
        refresh();
    }

    private void refresh() {
        boolean open = session != null && session.open;
        btnStart.setEnabled(!open);
        btnEnd.setEnabled(open);

        if (!open) {
            tvSessionInfo.setText(R.string.nfc_att_no_session);
            tvStats.setText("");
            history.clear();
            historyAdapter.notifyDataSetChanged();
            return;
        }

        tvSessionInfo.setText(getString(R.string.nfc_att_session_format, session.date));

        int enrolled = db.getStudentCount(classId);
        int present = db.countPresentForClassOnDate(classId, session.date);
        int notYet = Math.max(0, enrolled - present);
        int percent = enrolled == 0 ? 0 : (present * 100) / enrolled;
        tvStats.setText(getString(R.string.nfc_att_stats_format, enrolled, present, notYet, percent));

        history.clear();
        List<ScanLog> logs = db.listScanLogs(session.id, HISTORY_LIMIT);
        if (logs.isEmpty()) {
            history.add(getString(R.string.nfc_att_none_yet));
        } else {
            for (ScanLog l : logs) history.add(formatLog(l));
        }
        historyAdapter.notifyDataSetChanged();
    }

    private String formatLog(ScanLog l) {
        String time = l.scannedAt != null && l.scannedAt.length() >= 16 ? l.scannedAt.substring(11, 16) : "";
        String who = l.studentId != null && studentNames.containsKey(l.studentId)
                ? studentNames.get(l.studentId)
                : getString(R.string.nfc_att_label_unknown);
        return time + "  " + who + "  ·  " + label(l.scanStatus);
    }

    private String label(String status) {
        switch (status) {
            case "RECORDED": return getString(R.string.nfc_att_label_recorded);
            case "ALREADY_RECORDED": return getString(R.string.nfc_att_label_duplicate);
            case "UNKNOWN_CARD": return getString(R.string.nfc_att_label_unknown);
            case "STUDENT_NOT_IN_CLASS": return getString(R.string.nfc_att_label_not_in_class);
            case "SESSION_CLOSED": return getString(R.string.nfc_att_label_closed);
            default: return getString(R.string.nfc_att_label_other);
        }
    }
}
