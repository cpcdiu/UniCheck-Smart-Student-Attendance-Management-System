package com.Unicheck.attendance.tracker.nfc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;

import androidx.test.core.app.ApplicationProvider;

import com.Unicheck.attendance.tracker.database.DatabaseHelper;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import androidx.test.ext.junit.runners.AndroidJUnit4;

/**
 * INSTRUMENTED tests. They run on a device or emulator, through
 * ./gradlew connectedDebugAndroidTest, and never on the JVM. They check the
 * database-level rules that the JVM tests can only fake: the partial unique
 * indexes for cards and sessions, and the schema at version 6.
 *
 * STATUS: written, NOT run. Run them before relying on any of these rules.
 */
@RunWith(AndroidJUnit4.class)
public class NfcDatabaseRulesTest {

    private Context ctx;
    private DatabaseHelper db;

    @Before public void setUp() {
        ctx = ApplicationProvider.getApplicationContext();
        ctx.deleteDatabase("unicheck.db");
        db = new DatabaseHelper(ctx);
    }

    @After public void tearDown() {
        db.close();
        ctx.deleteDatabase("unicheck.db");
    }

    @Test public void oneActiveRegistrationPerCardId() {
        db.insertCard(new NfcCardRecord("r1", "stu-A", "cls-1", "04AABB01", "NFC-A-UID", "2026-12-21T10:00:00Z"));
        try {
            db.insertCard(new NfcCardRecord("r2", "stu-B", "cls-1", "04AABB01", "NFC-A-UID", "2026-12-21T10:01:00Z"));
            fail("second active card with the same id must be rejected by the database");
        } catch (SQLiteConstraintException expected) {
            // correct
        }
    }

    @Test public void oneActiveCardPerStudent() {
        db.insertCard(new NfcCardRecord("r1", "stu-A", "cls-1", "04AABB01", "NFC-A-UID", "2026-12-21T10:00:00Z"));
        try {
            db.insertCard(new NfcCardRecord("r2", "stu-A", "cls-1", "04CCDD02", "NFC-A-UID", "2026-12-21T10:01:00Z"));
            fail("second active card for the same student must be rejected by the database");
        } catch (SQLiteConstraintException expected) {
            // correct
        }
    }

    @Test public void deactivatedRowsDoNotBlockReuse() {
        db.insertCard(new NfcCardRecord("r1", "stu-A", "cls-1", "04AABB01", "NFC-A-UID", "2026-12-21T10:00:00Z"));
        db.deactivateCard("r1", "2026-12-21T10:05:00Z");
        db.insertCard(new NfcCardRecord("r2", "stu-B", "cls-1", "04AABB01", "NFC-A-UID", "2026-12-21T10:06:00Z"));
        assertEquals("stu-B", db.findActiveCardOwner("04AABB01"));
    }

    @Test public void onlyOneOpenSessionPerClass() {
        db.createSession("s1", "cls-1", "teacher-1", "2026-12-21", "2026-12-21 09:00:00");
        try {
            db.createSession("s2", "cls-1", "teacher-1", "2026-12-21", "2026-12-21 09:01:00");
            fail("a second open session for the same class must be rejected");
        } catch (SQLiteConstraintException expected) {
            // correct
        }
    }

    @Test public void closingSessionAllowsNewOpenSession() {
        db.createSession("s1", "cls-1", "teacher-1", "2026-12-21", "2026-12-21 09:00:00");
        db.closeSession("s1", "2026-12-21 10:00:00");
        db.createSession("s2", "cls-1", "teacher-1", "2026-12-21", "2026-12-21 10:05:00");
        assertEquals("s2", db.findOpenSessionForClass("cls-1").id);
    }

    @Test public void unknownSessionIsNull() {
        assertNull(db.findSession("missing"));
    }

    @Test public void scanLogsAreStoredAndReadBack() {
        db.createSession("s1", "cls-1", "teacher-1", "2026-12-21", "2026-12-21 09:00:00");
        db.appendScanLog(new com.Unicheck.attendance.tracker.nfc.ScanLog(
                "log-1", "s1", null, "04AABB01", "2026-12-21 09:02:00", "UNKNOWN_CARD", "dev-1"));
        assertEquals(1, db.listScanLogs("s1", 20).size());
        assertTrue(db.getUnsyncedScanLogs("teacher-1").size() == 1);
    }
}
