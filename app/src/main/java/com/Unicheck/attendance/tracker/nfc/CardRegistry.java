package com.Unicheck.attendance.tracker.nfc;

import java.util.UUID;

/**
 * Registration rules for student NFC cards. Android-free, so it is unit tested
 * on the JVM against a fake {@link NfcCardStore}.
 *
 * Rules:
 *  - A card id may have at most one ACTIVE registration. Presenting a card that
 *    belongs to a different student is rejected.
 *  - A student may have at most one ACTIVE card. Registering a new card for a
 *    student replaces (deactivates) the previous one, which covers lost cards.
 *  - Re-registering the card a student already holds is a no-op that reports
 *    ALREADY_REGISTERED_TO_THIS_STUDENT.
 *  - The whole operation runs in one transaction.
 */
public final class CardRegistry {

    public enum Outcome {
        REGISTERED,
        ALREADY_REGISTERED_TO_THIS_STUDENT,
        CARD_BELONGS_TO_ANOTHER_STUDENT,
        INVALID_CARD_ID
    }

    public static final class Result {
        public final Outcome outcome;
        /** Row id of the card this registration replaced, or null. */
        public final String replacedCardRowId;

        Result(Outcome outcome, String replacedCardRowId) {
            this.outcome = outcome;
            this.replacedCardRowId = replacedCardRowId;
        }
    }

    private final NfcCardStore store;

    public CardRegistry(NfcCardStore store) {
        this.store = store;
    }

    public Result register(String studentId, String classId, String cardIdentifier,
                           String cardType, String nowIso) {
        if (studentId == null || studentId.isEmpty()
                || classId == null || classId.isEmpty()
                || cardIdentifier == null || cardIdentifier.isEmpty()) {
            return new Result(Outcome.INVALID_CARD_ID, null);
        }
        final Result[] holder = new Result[1];
        store.runInTransaction(() -> holder[0] = registerInternal(
                studentId, classId, cardIdentifier, cardType, nowIso));
        return holder[0];
    }

    private Result registerInternal(String studentId, String classId, String cardIdentifier,
                                    String cardType, String nowIso) {
        String owner = store.findActiveCardOwner(cardIdentifier);
        if (owner != null) {
            return owner.equals(studentId)
                    ? new Result(Outcome.ALREADY_REGISTERED_TO_THIS_STUDENT, null)
                    : new Result(Outcome.CARD_BELONGS_TO_ANOTHER_STUDENT, null);
        }
        String previousRowId = store.findActiveCardRowIdForStudent(studentId);
        if (previousRowId != null) {
            store.deactivateCard(previousRowId, nowIso);
        }
        store.insertCard(new NfcCardRecord(
                UUID.randomUUID().toString(), studentId, classId,
                cardIdentifier, cardType, nowIso));
        return new Result(Outcome.REGISTERED, previousRowId);
    }
}
