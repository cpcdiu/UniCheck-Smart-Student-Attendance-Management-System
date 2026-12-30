package com.Unicheck.attendance.tracker.ui.screens

import com.Unicheck.attendance.tracker.models.ClassModel

/**
 * UI-only state for the teacher dashboard (MainActivity / Phase 3b,
 * docs/MIGRATION_PLAN.md). Every field here corresponds 1:1 to a value
 * MainActivity.java already computed and pushed into a TextView/adapter —
 * tvWelcome.setText(...), tvStats.setText(...), tvSyncBadge.setText(...) +
 * setTextColor(...), classList/adapter.notifyDataSetChanged(), and
 * swipeRefresh.setRefreshing(...). Nothing here is computed in Compose;
 * MainActivity computes the values exactly as before (DatabaseHelper
 * queries, SyncManager counts) and assigns them through
 * MainComposeController.
 */
data class MainUiState(
    val welcomeText: String = "",
    val statsText: String = "",
    val syncBadgeText: String = "",
    val syncBadgeIsOk: Boolean = true, // true -> present_green, false -> absent_red (same color rule as before)
    val classes: List<ClassModel> = emptyList(),
    val isRefreshing: Boolean = false,
    // false until the first local load finishes. The skeleton shows until then.
    val isLoaded: Boolean = false,
)
