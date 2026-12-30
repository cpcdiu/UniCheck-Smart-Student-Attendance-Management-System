package com.Unicheck.attendance.tracker.nfc;

import android.content.Context;
import android.nfc.NfcAdapter;

/**
 * Reports whether NFC attendance can be offered on this device. NFC is optional:
 * every caller must fall back to manual attendance when this is not AVAILABLE.
 */
public final class NfcCapability {

    public enum Status { NOT_SUPPORTED, DISABLED, AVAILABLE }

    private NfcCapability() {}

    public static Status check(Context context) {
        NfcAdapter adapter = NfcAdapter.getDefaultAdapter(context.getApplicationContext());
        if (adapter == null) return Status.NOT_SUPPORTED;
        return adapter.isEnabled() ? Status.AVAILABLE : Status.DISABLED;
    }
}
