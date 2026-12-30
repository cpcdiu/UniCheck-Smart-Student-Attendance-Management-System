package com.Unicheck.attendance.tracker.nfc;

import android.nfc.Tag;
import android.nfc.tech.NfcA;

import java.util.Arrays;
import java.util.Locale;

/**
 * Prototype identifier: reads the NFC-A UID of a tag and nothing else.
 *
 * SECURITY LIMITATION: this is NOT clone-proof and NOT a secure credential.
 * A UID is publicly readable and can be copied or emulated. Use it only as a
 * convenience identifier in environments where that risk is accepted. Do not
 * describe attendance based on it as cryptographically verified.
 */
public final class UidCardAuthenticator implements CardAuthenticator {

    public static final String TYPE = "NFC-A-UID";

    @Override public String readCardId(Tag tag) {
        if (tag == null) return null;
        if (!Arrays.asList(tag.getTechList()).contains(NfcA.class.getName())) return null;
        byte[] uid = tag.getId();
        if (uid == null || uid.length == 0) return null;
        StringBuilder sb = new StringBuilder(uid.length * 2);
        for (byte b : uid) sb.append(String.format(Locale.ROOT, "%02X", b));
        return sb.toString();
    }

    @Override public String cardType() {
        return TYPE;
    }
}
