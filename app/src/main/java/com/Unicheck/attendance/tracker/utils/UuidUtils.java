package com.Unicheck.attendance.tracker.utils;

import java.util.UUID;

/**
 * Generates client-side UUIDs for classes, students, and attendance rows.
 *
 * Why client-side instead of letting Supabase auto-generate them: this app is
 * offline-first — a teacher needs to create a class on a plane with no signal
 * and have it immediately usable (add students, mark attendance) before any
 * sync ever happens. If the ID came from the server, nothing created offline
 * would have a real ID until the next successful upload, which breaks every
 * foreign-key relationship in the meantime. Generating the UUID on-device
 * means the ID is correct and permanent from the moment of creation, whether
 * or not the device ever sees the internet again before that record syncs.
 */
public class UuidUtils {
    public static String generate() {
        return UUID.randomUUID().toString();
    }
}
