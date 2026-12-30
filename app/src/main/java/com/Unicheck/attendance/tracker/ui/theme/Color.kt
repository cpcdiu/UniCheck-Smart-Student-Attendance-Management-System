package com.Unicheck.attendance.tracker.ui.theme

import androidx.compose.ui.graphics.Color

// Mirrors app/src/main/res/values/colors.xml exactly. Kept as a single
// source of truth comment here rather than reading XML colors at runtime,
// since Compose color roles need compile-time Color values; if colors.xml
// changes, update both — see docs/MIGRATION_PLAN.md Phase 3.

val UcPrimary = Color(0xFF2A3EB1)
val UcPrimaryDark = Color(0xFF1B2B85)
val UcPrimaryDarker = Color(0xFF141F63)
val UcPrimaryLight = Color(0xFFE8EAFB)
val UcPrimarySoft = Color(0xFFEEF0FC)

val UcGradientStart = Color(0xFF2A3EB1)
val UcGradientEnd = Color(0xFF4E5FE0)

val UcAccent = Color(0xFFF5A524)
val UcWhite = Color(0xFFFFFFFF)
val UcBackground = Color(0xFFF5F6FC)
val UcSurface = Color(0xFFFFFFFF)
val UcSurfaceAlt = Color(0xFFF9FAFE)

val UcTextPrimary = Color(0xFF171A2B)
val UcTextSecondary = Color(0xFF5F647B)
val UcTextTertiary = Color(0xFFA0A4B8)
val UcTextOnPrimary = Color(0xFFFFFFFF)
val UcTextOnPrimaryMuted = Color(0xFFE2E6FF)

val UcPresentGreen = Color(0xFF0B7A60)
val UcPresentBg = Color(0xFFE4F7F1)
val UcAbsentRed = Color(0xFFE5484D)
val UcAbsentBg = Color(0xFFFDEBEC)
val UcAmber = Color(0xFFDC8A0E)
val UcAmberBg = Color(0xFFFDF3E0)

val UcDivider = Color(0xFFEAECF5)

// Dark-mode palette mirrors app/src/main/res/values-night/colors.xml.
val UcDarkPrimary = Color(0xFF9BABFF)
val UcDarkPrimaryLight = Color(0xFF242B47)
val UcDarkGradientStart = Color(0xFF1B2B85)
val UcDarkGradientEnd = Color(0xFF2B3B96)
val UcDarkBackground = Color(0xFF10121A)
val UcDarkSurface = Color(0xFF181A24)
val UcDarkSurfaceVariant = Color(0xFF232633)
val UcDarkTextSecondary = Color(0xFFA0A4B8)
val UcDarkPresentGreen = Color(0xFF34D3AE)
val UcDarkPresentBg = Color(0xFF12332B)
val UcDarkAbsentRed = Color(0xFFFF7B80)
val UcDarkErrorContainer = Color(0xFF3A1519)
val UcDarkAmber = Color(0xFFFBBF4D)
val UcDarkAmberBg = Color(0xFF382A12)
val UcDarkDivider = Color(0xFF2D3142)
