package com.Unicheck.attendance.tracker.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Unicheck.attendance.tracker.R
import com.Unicheck.attendance.tracker.models.ClassModel
import com.Unicheck.attendance.tracker.ui.components.SkeletonDashboard
import com.Unicheck.attendance.tracker.ui.theme.UcTheme
import com.Unicheck.attendance.tracker.ui.theme.UcWhite
import com.Unicheck.attendance.tracker.ui.theme.UniCheckTheme

/**
 * Compose replacement for res/layout/activity_main.xml (Phase 3b,
 * docs/MIGRATION_PLAN.md): the teacher dashboard. UI ONLY — all actions
 * delegate back to MainActivity.java via callbacks.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: MainUiState,
    onRefresh: () -> Unit,
    onClassClick: (ClassModel) -> Unit,
    onCreateClass: () -> Unit,
    onHistory: () -> Unit,
    onMyRoutine: () -> Unit,
    onUpload: () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = uiState.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Crossfade(targetState = uiState.isLoaded, label = "dashboardHandoff") { loaded ->
            if (loaded) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    item {
                        WelcomeStatsCard(uiState.welcomeText, uiState.statsText)
                    }
                    item {
                        SyncCard(
                            badgeText = uiState.syncBadgeText,
                            badgeIsOk = uiState.syncBadgeIsOk,
                            onUpload = onUpload,
                        )
                    }
                    item {
                        QuickActionsRow(onHistory = onHistory, onMyRoutine = onMyRoutine)
                    }
                    item {
                        ClassesSectionHeader(
                            count = uiState.classes.size,
                            onCreateClass = onCreateClass,
                        )
                    }
                    if (uiState.classes.isEmpty()) {
                        item {
                            EmptyClassesCard(onCreateClass = onCreateClass)
                        }
                    } else {
                        items(uiState.classes, key = { it.id ?: it.className }) { cls ->
                            ClassRow(cls, onClick = { onClassClick(cls) })
                        }
                    }
                }
            } else {
                SkeletonDashboard()
            }
        }
    }
}

@Composable
private fun WelcomeStatsCard(welcomeText: String, statsText: String) {
    val ucColors = UcTheme.colors
    val startColor = ucColors.gradientStart
    val endColor = ucColors.gradientEnd

    // Parse "Classes: X   |   Students: Y   |   Today marked: Z" into structured
    // columns matching AdminDashboard's hero; fall back to raw text if format differs.
    val parsedStats = remember(statsText) {
        val parts = statsText.split("|").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size == 3 && parts.all { it.contains(":") }) {
            parts.map { part ->
                val idx = part.lastIndexOf(':')
                val label = part.substring(0, idx).trim()
                val value = part.substring(idx + 1).trim()
                label to value
            }
        } else {
            emptyList()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(startColor, endColor))),
    ) {
        Column(modifier = Modifier.padding(22.dp)) {
            Text(
                text = welcomeText,
                style = MaterialTheme.typography.headlineMedium,
                color = UcWhite,
            )
            Text(
                text = "Your teaching overview",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = ucColors.onPrimaryMuted,
                modifier = Modifier.padding(top = 4.dp),
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp)
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.14f)),
            )

            if (parsedStats.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    parsedStats.forEach { (label, value) ->
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = value,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                color = UcWhite,
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = ucColors.onPrimaryMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = statsText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = ucColors.onPrimaryMuted,
                )
            }
        }
    }
}

@Composable
private fun SyncCard(badgeText: String, badgeIsOk: Boolean, onUpload: () -> Unit) {
    val ucColors = UcTheme.colors
    val hasConflict = remember(badgeText) { badgeText.contains("conflict", ignoreCase = true) }

    val statusTint = when {
        badgeIsOk -> ucColors.present
        hasConflict -> ucColors.absent
        else -> ucColors.amber
    }
    val statusBg = when {
        badgeIsOk -> ucColors.presentBg
        hasConflict -> ucColors.absentBg
        else -> ucColors.amberBg
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(statusBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(
                            id = if (badgeIsOk) R.drawable.ic_check_circle else R.drawable.ic_upload,
                        ),
                        contentDescription = null,
                        tint = statusTint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.padding(start = 12.dp)) {
                    Text(
                        text = stringResource(id = R.string.cloud_sync),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelMedium,
                        color = statusTint,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Button(
                onClick = onUpload,
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_upload),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(id = R.string.upload),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun QuickActionsRow(onHistory: () -> Unit, onMyRoutine: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = onHistory,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_history),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(id = R.string.history),
                style = MaterialTheme.typography.labelLarge,
            )
        }
        OutlinedButton(
            onClick = onMyRoutine,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
        ) {
            Icon(
                painter = painterResource(id = R.drawable.ic_calendar),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Routine",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun ClassesSectionHeader(count: Int, onCreateClass: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp, start = 4.dp),
    ) {
        Text(
            text = stringResource(id = R.string.my_classes),
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (count > 0) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(UcTheme.colors.primaryTileBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    text = count.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onCreateClass) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(id = R.string.new_class),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * Matches item_class.xml's visual polish: 48dp rounded icon tile, 1dp
 * border stroke, 20dp corners, Material ripple feedback, and chevron arrow.
 */
@Composable
private fun ClassRow(cls: ClassModel, onClick: () -> Unit) {
    val tileBg = UcTheme.colors.primaryTileBg

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(tileBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_class),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp),
            ) {
                Text(
                    text = cls.className,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (!cls.section.isNullOrEmpty()) "Section: ${cls.section}" else "No section set",
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                painter = painterResource(id = R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun EmptyClassesCard(onCreateClass: () -> Unit) {
    val tileBg = UcTheme.colors.primaryTileBg

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tileBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_class),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "No classes yet",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Create your first class to add students and track attendance.",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 6.dp, bottom = 18.dp),
            )
            Button(
                onClick = onCreateClass,
                shape = RoundedCornerShape(16.dp),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(id = R.string.new_class))
            }
        }
    }
}

private fun previewClass(id: String, name: String, section: String): ClassModel =
    ClassModel().apply {
        this.id = id
        this.className = name
        this.section = section
    }

@Preview(name = "Dashboard (Light)")
@Composable
private fun DashboardLightPreview() {
    val sample = listOf(
        previewClass("1", "Software Engineering", "66_K1"),
        previewClass("2", "Data Structures & Algorithms", "64_A"),
    )
    UniCheckTheme(darkTheme = false) {
        DashboardScreen(
            uiState = MainUiState(
                welcomeText = "Hello, Prof. Rahman 👋",
                statsText = "Classes: 2   |   Students: 84   |   Today marked: 38",
                syncBadgeText = "✓ All backed up",
                syncBadgeIsOk = true,
                classes = sample,
                isLoaded = true,
            ),
            onRefresh = {},
            onClassClick = {},
            onCreateClass = {},
            onHistory = {},
            onMyRoutine = {},
            onUpload = {},
        )
    }
}

@Preview(name = "Dashboard (Dark - Pending)")
@Composable
private fun DashboardDarkPreview() {
    val sample = listOf(
        previewClass("1", "Software Engineering", "66_K1"),
    )
    UniCheckTheme(darkTheme = true) {
        DashboardScreen(
            uiState = MainUiState(
                welcomeText = "Hello, Prof. Rahman 👋",
                statsText = "Classes: 1   |   Students: 42   |   Today marked: 0",
                syncBadgeText = "5 pending backup",
                syncBadgeIsOk = false,
                classes = sample,
                isLoaded = true,
            ),
            onRefresh = {},
            onClassClick = {},
            onCreateClass = {},
            onHistory = {},
            onMyRoutine = {},
            onUpload = {},
        )
    }
}
