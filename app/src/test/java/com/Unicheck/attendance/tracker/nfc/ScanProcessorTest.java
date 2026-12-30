package com.Unicheck.attendance.tracker.nfc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

/** JVM tests for ScanProcessor against an in-memory ScanStore. */
public class ScanProcessorTest {

    static final class FakeScanStore implements ScanStore {
        final Map<String, ScanSession> sessions = new HashMap<>();
        final Map<String, String> cards = new HashMap<>();       // card -> studentId (active only)
        final Map<String, String> classOf = new HashMap<>();     // studentId -> classId
        final Map<String, String> attendance = new HashMap<>();  // studentId|date -> status
        final List<ScanLog> logs = new ArrayList<>();
        int marked = 0;

        @Override public ScanSession findSession(String id) { return sessions.get(id); }
        @Override public boolean studentBelongsToClass(String s, String c) { return c.equals(classOf.get(s)); }
        @Override public String findAttendanceStatus(String s, String c, String d) { return attendance.get(s + "|" + d); }
        @Override public void markPresent(String s, String c, String d, String o, String now) {
            marked++;
            attendance.put(s + "|" + d, "present");
        }
        @Override public void appendScanLog(ScanLog l) { logs.add(l); }
        @Override public String findActiveCardOwner(String card) { return cards.get(card); }
        @Override public String findActiveCardRowIdForStudent(String s) { return null; }
        @Override public void deactivateCard(String r, String at) {}
        @Override public void insertCard(NfcCardRecord r) {}
        @Override public void runInTransaction(Runnable work) { work.run(); }
    }

    private static final String TEACHER = "teacher-1";
    private static final String CLASS = "class-1";
    private static final String DATE = "2026-12-21";
    private static final String NOW = "2026-12-21 09:00:00";
    private static final String DEVICE = "device-A";

    private FakeScanStore store;
    private ScanProcessor processor;

    @Before public void setUp() {
        store = new FakeScanStore();
        store.sessions.put("sess-1", new ScanSession("sess-1", CLASS, TEACHER, DATE, true));
        store.cards.put("CARD-A", "stu-A");
        store.classOf.put("stu-A", CLASS);
        store.cards.put("CARD-X", "stu-X");
        store.classOf.put("stu-X", "other-class");
        processor = new ScanProcessor(store);
    }

    @Test public void validScanRecordsPresentAndLogs() {
        ScanProcessor.Result r = processor.process("sess-1", TEACHER, "CARD-A", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.RECORDED, r.outcome);
        assertEquals("stu-A", r.studentId);
        assertEquals(1, store.marked);
        assertEquals(1, store.logs.size());
        assertEquals("RECORDED", store.logs.get(0).scanStatus);
    }

    @Test public void secondScanOfSameStudentIsDuplicateAndWritesNothing() {
        processor.process("sess-1", TEACHER, "CARD-A", DEVICE, NOW);
        ScanProcessor.Result r = processor.process("sess-1", TEACHER, "CARD-A", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.ALREADY_RECORDED, r.outcome);
        assertEquals(1, store.marked);
        assertEquals("ALREADY_RECORDED", store.logs.get(1).scanStatus);
    }

    @Test public void unknownCardIsLoggedWithoutStudent() {
        ScanProcessor.Result r = processor.process("sess-1", TEACHER, "NOT-REGISTERED", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.UNKNOWN_CARD, r.outcome);
        assertNull(r.studentId);
        assertNull(store.logs.get(0).studentId);
        assertEquals(0, store.marked);
    }

    @Test public void studentFromAnotherClassIsRejected() {
        ScanProcessor.Result r = processor.process("sess-1", TEACHER, "CARD-X", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.STUDENT_NOT_IN_CLASS, r.outcome);
        assertEquals(0, store.marked);
        assertEquals("STUDENT_NOT_IN_CLASS", store.logs.get(0).scanStatus);
    }

    @Test public void closedSessionRejectsScanAndLogsIt() {
        store.sessions.put("sess-closed", new ScanSession("sess-closed", CLASS, TEACHER, DATE, false));
        ScanProcessor.Result r = processor.process("sess-closed", TEACHER, "CARD-A", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.SESSION_CLOSED, r.outcome);
        assertEquals(0, store.marked);
        assertEquals("SESSION_CLOSED", store.logs.get(0).scanStatus);
    }

    @Test public void otherTeachersSessionIsRejectedSilently() {
        ScanProcessor.Result r = processor.process("sess-1", "teacher-2", "CARD-A", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.NOT_YOUR_SESSION, r.outcome);
        assertEquals(0, store.marked);
        assertEquals(0, store.logs.size()); // no audit row written into a session that isn't ours
    }

    @Test public void missingSessionIsRejectedSilently() {
        ScanProcessor.Result r = processor.process("no-such", TEACHER, "CARD-A", DEVICE, NOW);
        assertEquals(ScanProcessor.Outcome.SESSION_NOT_FOUND, r.outcome);
        assertEquals(0, store.logs.size());
    }

    @Test public void emptyCardIsInvalidAndSilent() {
        assertEquals(ScanProcessor.Outcome.INVALID_CARD,
                processor.process("sess-1", TEACHER, "", DEVICE, NOW).outcome);
        assertEquals(0, store.logs.size());
    }

    @Test public void everyAttributableScanIsLoggedOnce() {
        processor.process("sess-1", TEACHER, "CARD-A", DEVICE, NOW);  // recorded
        processor.process("sess-1", TEACHER, "CARD-A", DEVICE, NOW);  // duplicate
        processor.process("sess-1", TEACHER, "NOPE", DEVICE, NOW);    // unknown
        assertEquals(3, store.logs.size());
    }
}
