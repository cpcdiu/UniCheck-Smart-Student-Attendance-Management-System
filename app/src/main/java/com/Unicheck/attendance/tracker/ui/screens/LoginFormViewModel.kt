package com.Unicheck.attendance.tracker.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/**
 * Holds ONLY the password field's text for LoginScreen (Phase 3 security
 * clarification — see docs/MIGRATION_PLAN.md "Phase 3-verify / password
 * state security"). This exists for exactly one reason: a plain
 * `androidx.lifecycle.ViewModel` is retained in memory across a
 * configuration-change recreation (e.g. rotation) via the framework's
 * `ViewModelStore`, but — unlike `rememberSaveable` — it is never
 * serialized into the Activity's saved-instance-state `Bundle`, so the
 * password text is never written anywhere that could be persisted to disk
 * (the system does persist saved-instance-state Bundles in some
 * process-death scenarios). `email` and the password-visibility toggle
 * carry no such sensitivity and correctly stay on `rememberSaveable` in
 * LoginScreen, matching the original EditText-based screen's behavior
 * (including surviving process death, which is fine for a non-secret
 * value).
 *
 * Trade-off, stated plainly: on full process death (not just rotation),
 * this ViewModel's state — like any plain ViewModel's — is NOT restored,
 * so a password typed before process death must be retyped. This is a
 * deliberate, safer choice: the alternative (surviving process death)
 * would require writing the password into the same persisted Bundle
 * channel this fix exists to avoid. The original EditText-based screen
 * did not make this trade-off explicitly — it relied on
 * EditText's default view-state saving, which also writes password text
 * into the saved-instance-state Bundle for any View with an id unless
 * `android:saveEnabled="false"` is set, which the original layout did not
 * set. So this is a deliberate, modest security IMPROVEMENT over the
 * original's latent behavior, not merely a preserved one.
 */
class LoginFormViewModel : ViewModel() {
    var password: String by mutableStateOf("")
}
