package com.Unicheck.attendance.tracker.nfc;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Before;
import org.junit.Test;

/**
 * JVM tests for CardRegistry against an in-memory NfcCardStore. These cover the
 * registration rules only. They do not exercise SQLite, the partial unique
 * indexes, or real NFC hardware. Those need instrumented tests on a device.
 */
public class CardRegistryTest {

    /** In-memory store. Mirrors the DB rules: one active card per id, one per student. */
    static final class FakeStore implements NfcCardStore {
        final List<NfcCardRecord> rows = new ArrayList<>();
        final Map<String, Boolean> active = new HashMap<>();
        int transactions = 0;

        @Override public String findActiveCardOwner(String cardId) {
            for (NfcCardRecord r : rows)
                if (r.cardIdentifier.equals(cardId) && active.get(r.id)) return r.studentId;
            return null;
        }
        @Override public String findActiveCardRowIdForStudent(String studentId) {
            for (NfcCardRecord r : rows)
                if (r.studentId.equals(studentId) && active.get(r.id)) return r.id;
            return null;
        }
        @Override public void deactivateCard(String rowId, String at) {
            active.put(rowId, false);
        }
        @Override public void insertCard(NfcCardRecord r) {
            if (findActiveCardOwner(r.cardIdentifier) != null)
                throw new IllegalStateException("unique active card id violated");
            if (findActiveCardRowIdForStudent(r.studentId) != null)
                throw new IllegalStateException("unique active student violated");
            rows.add(r);
            active.put(r.id, true);
        }
        @Override public void runInTransaction(Runnable work) {
            transactions++;
            work.run();
        }
    }

    private FakeStore store;
    private CardRegistry registry;
    private static final String NOW = "2026-12-21T10:00:00Z";

    @Before public void setUp() {
        store = new FakeStore();
        registry = new CardRegistry(store);
    }

    @Test public void newCardIsRegistered() {
        CardRegistry.Result r = registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        assertEquals(CardRegistry.Outcome.REGISTERED, r.outcome);
        assertNull(r.replacedCardRowId);
        assertEquals("stu-1", store.findActiveCardOwner("04AABB01"));
    }

    @Test public void cardAlreadyHeldByAnotherStudentIsRejected() {
        registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        CardRegistry.Result r = registry.register("stu-2", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        assertEquals(CardRegistry.Outcome.CARD_BELONGS_TO_ANOTHER_STUDENT, r.outcome);
        assertEquals("stu-1", store.findActiveCardOwner("04AABB01"));
        assertNull(store.findActiveCardRowIdForStudent("stu-2"));
    }

    @Test public void sameStudentSameCardIsNoOp() {
        registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        int rowsBefore = store.rows.size();
        CardRegistry.Result r = registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        assertEquals(CardRegistry.Outcome.ALREADY_REGISTERED_TO_THIS_STUDENT, r.outcome);
        assertEquals(rowsBefore, store.rows.size());
    }

    @Test public void replacingLostCardDeactivatesOldCard() {
        registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        String oldRow = store.findActiveCardRowIdForStudent("stu-1");
        CardRegistry.Result r = registry.register("stu-1", "cls-1", "04CCDD02", "NFC-A-UID", NOW);
        assertEquals(CardRegistry.Outcome.REGISTERED, r.outcome);
        assertEquals(oldRow, r.replacedCardRowId);
        assertNull(store.findActiveCardOwner("04AABB01"));          // old card no longer active
        assertEquals("stu-1", store.findActiveCardOwner("04CCDD02")); // new card active
    }

    @Test public void oldReplacedCardCanBeReassignedAfterDeactivation() {
        registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        registry.register("stu-1", "cls-1", "04CCDD02", "NFC-A-UID", NOW);
        CardRegistry.Result r = registry.register("stu-2", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        assertEquals(CardRegistry.Outcome.REGISTERED, r.outcome);
        assertEquals("stu-2", store.findActiveCardOwner("04AABB01"));
    }

    @Test public void missingIdentifiersAreInvalid() {
        assertEquals(CardRegistry.Outcome.INVALID_CARD_ID,
                registry.register("stu-1", "cls-1", null, "NFC-A-UID", NOW).outcome);
        assertEquals(CardRegistry.Outcome.INVALID_CARD_ID,
                registry.register("stu-1", "cls-1", "", "NFC-A-UID", NOW).outcome);
        assertEquals(CardRegistry.Outcome.INVALID_CARD_ID,
                registry.register("", "cls-1", "04AABB01", "NFC-A-UID", NOW).outcome);
        assertEquals(0, store.rows.size());
    }

    @Test public void registrationRunsInsideOneTransaction() {
        registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        assertEquals(1, store.transactions);
    }

    @Test public void replacedCardKeepsHistoryRow() {
        registry.register("stu-1", "cls-1", "04AABB01", "NFC-A-UID", NOW);
        registry.register("stu-1", "cls-1", "04CCDD02", "NFC-A-UID", NOW);
        assertNotNull(store.findActiveCardRowIdForStudent("stu-1"));
        assertEquals(2, store.rows.size()); // history kept, only one active
    }
}
