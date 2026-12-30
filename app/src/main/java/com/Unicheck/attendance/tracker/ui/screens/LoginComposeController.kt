package com.Unicheck.attendance.tracker.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Lets LoginActivity.java (plain Java, no Compose runtime knowledge needed
 * beyond this class) push loading/error UI state into the Compose
 * LoginScreen. LoginActivity keeps calling plain setter methods exactly the
 * way it previously called `pd.show()` / `pd.dismiss()` / `etEmail.setError(...)`
 * on the old View-based UI — only the underlying implementation changed, not
 * the shape of what LoginActivity does.
 *
 * One instance is created per LoginActivity instance and shared between the
 * Activity (which writes to it) and the composition (which reads from it
 * reactively via Compose's state observation).
 */
class LoginComposeController {
    var state: LoginUiState by mutableStateOf(LoginUiState())
        private set

    fun setLoading(loading: Boolean) {
        state = state.copy(isLoading = loading, emailError = null, passwordError = null)
    }

    // NOTE (found during Phase 3 verification): setEmailError/setPasswordError
    // each clear BOTH error fields, not just their own, before setting the
    // new one. The old View-based code (independent EditText.setError() calls
    // per field) never had this issue since each field's error was fully
    // separate state; a naive copy(emailError = message) here would leave a
    // stale passwordError from a PREVIOUS failed attempt visible alongside a
    // new emailError from the CURRENT attempt. Clearing both avoids that.
    fun setEmailError(message: String?) {
        state = state.copy(isLoading = false, emailError = message, passwordError = null)
    }

    fun setPasswordError(message: String?) {
        state = state.copy(isLoading = false, emailError = null, passwordError = message)
    }

    fun clearErrors() {
        state = state.copy(emailError = null, passwordError = null)
    }
}
