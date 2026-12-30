package com.Unicheck.attendance.tracker.nfc;

/**
 * Persistence seam for NFC card registrations. Business rules live in
 * {@link CardRegistry}, which depends only on this interface, so they can be
 * tested on a plain JVM without Android. {@code DatabaseHelper} implements it
 * against the local SQLite {@code nfc_cards} table.
 */
public interface NfcCardStore {

    /** @return the student id that holds an ACTIVE registration for this card, or null. */
    String findActiveCardOwner(String cardIdentifier);

    /** @return the row id of the student's ACTIVE card, or null if none. */
    String findActiveCardRowIdForStudent(String studentId);

    /** Marks a card row inactive. Used when a card is replaced. */
    void deactivateCard(String cardRowId, String deactivatedAt);

    /**
     * Inserts an ACTIVE registration. Implementations must enforce uniqueness
     * (one active card per card id, one active card per student) and throw if violated.
     */
    void insertCard(NfcCardRecord record);

    /** Runs {@code work} atomically: all of its writes commit, or none do. */
    void runInTransaction(Runnable work);
}
