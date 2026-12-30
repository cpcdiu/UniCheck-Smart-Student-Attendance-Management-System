package com.Unicheck.attendance.tracker.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.Unicheck.attendance.tracker.models.ClassModel

/**
 * Lets MainActivity.java push dashboard state into the Compose
 * DashboardScreen, the same role LoginComposeController plays for
 * LoginScreen (see that class's doc comment for the general pattern).
 * MainActivity calls these setters from exactly the places it previously
 * wrote to tvWelcome/tvStats/tvSyncBadge/adapter/swipeRefresh.
 */
class MainComposeController {
    var state: MainUiState by mutableStateOf(MainUiState())
        private set

    fun setWelcomeText(text: String) {
        state = state.copy(welcomeText = text)
    }

    /** Mirrors MainActivity.updateStats()'s single formatted string. */
    fun setStatsText(text: String) {
        state = state.copy(statsText = text)
    }

    /** Mirrors MainActivity.updateSyncBadge()'s text + color pair. */
    fun setSyncBadge(text: String, isOk: Boolean) {
        state = state.copy(syncBadgeText = text, syncBadgeIsOk = isOk)
    }

    /** Mirrors MainActivity.reloadLocalData()'s classList mutation + adapter.notifyDataSetChanged(). */
    fun setClasses(classes: List<ClassModel>) {
        state = state.copy(classes = classes)
    }

    /** Called once local data has loaded, which ends the skeleton. */
    fun setLoaded(loaded: Boolean) {
        state = state.copy(isLoaded = loaded)
    }

    /** Mirrors swipeRefresh.setRefreshing(boolean). */
    fun setRefreshing(refreshing: Boolean) {
        state = state.copy(isRefreshing = refreshing)
    }
}
