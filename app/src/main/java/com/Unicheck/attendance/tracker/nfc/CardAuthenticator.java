package com.Unicheck.attendance.tracker.nfc;

import android.nfc.Tag;

/**
 * Seam between NFC hardware and attendance logic. Everything above this
 * interface works with normalized identifier strings only.
 *
 * SECURITY: an identifier read by any implementation is a bookkeeping label,
 * NOT a proof that the holder owns a specific physical card. Plain NFC-A UIDs
 * can be read and emulated with inexpensive hardware. A future
 * cryptographic implementation (for example, MIFARE DESFire EV3 challenge-
 * response) can replace {@link UidCardAuthenticator} without changing
 * {@link CardRegistry} or the attendance code.
 */
public interface CardAuthenticator {

    /**
     * @return a normalized, non-empty card identifier, or null if this tag is
     *         not supported by this implementation.
     */
    String readCardId(Tag tag);

    /** Stored with each registration so future card types can be told apart. */
    String cardType();
}
