package com.Unicheck.attendance.tracker.nfc;

import android.app.Activity;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.os.Handler;
import android.os.Looper;

/**
 * Foreground NFC reader for one Activity. Owned by the Activity and driven from
 * its lifecycle: call {@link #start()} in onResume and {@link #stop()} in onPause.
 * enableReaderMode is only allowed while the Activity is in the foreground.
 *
 * NFC is optional. When {@link #isAvailable()} is false the Activity must fall
 * back to manual attendance. This class never throws for missing hardware.
 *
 * Threading: the platform delivers tags on a binder thread. Card identification
 * happens there, and the listener is always called on the main thread.
 */
public final class NfcReaderManager {

    public interface Listener {
        /** A supported card was read. cardId is normalized and non-empty. */
        void onCardRead(String cardId, String cardType);

        /** A tag was present but this authenticator cannot identify it. */
        void onUnsupportedTag();
    }

    private final Activity activity;
    private final NfcAdapter adapter;
    private final CardAuthenticator authenticator;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean active;

    public NfcReaderManager(Activity activity, CardAuthenticator authenticator, Listener listener) {
        this.activity = activity;
        this.authenticator = authenticator;
        this.listener = listener;
        this.adapter = NfcAdapter.getDefaultAdapter(activity.getApplicationContext());
    }

    /** True only when NFC hardware exists and the user has NFC switched on. */
    public boolean isAvailable() {
        return adapter != null && adapter.isEnabled();
    }

    public void start() {
        if (!isAvailable() || active) return;
        int flags = NfcAdapter.FLAG_READER_NFC_A | NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK;
        adapter.enableReaderMode(activity, this::onTag, flags, null);
        active = true;
    }

    public void stop() {
        if (!active) return;
        adapter.disableReaderMode(activity);
        active = false;
    }

    private void onTag(Tag tag) {
        String id = authenticator.readCardId(tag);
        String type = authenticator.cardType();
        main.post(() -> {
            if (!active) return; // reader stopped between the tap and delivery
            if (id == null) listener.onUnsupportedTag();
            else listener.onCardRead(id, type);
        });
    }
}
