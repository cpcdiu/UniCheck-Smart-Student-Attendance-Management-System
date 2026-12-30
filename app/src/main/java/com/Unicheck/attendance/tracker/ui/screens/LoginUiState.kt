package com.Unicheck.attendance.tracker.ui.screens

/**
 * UI-only state for LoginScreen. Deliberately minimal and free of any
 * networking/session concepts — LoginActivity.java owns all of that and
 * only tells this screen what to display (is a sign-in in flight, what
 * field errors to show). See docs/MIGRATION_PLAN.md Phase 3a: the
 * Compose layer is a thin view, not a reimplementation of the existing
 * sign-in logic.
 *
 * emailError/passwordError mirror the exact validation messages
 * LoginActivity.attemptLogin() already used via EditText.setError(...)
 * ("Enter your email" / "Enter your password"), so visible behavior for
 * an empty field is unchanged, just rendered as Compose supporting text
 * instead of a legacy EditText error popup.
 */
data class LoginUiState(
    val isLoading: Boolean = false,
    val emailError: String? = null,
    val passwordError: String? = null,
)
