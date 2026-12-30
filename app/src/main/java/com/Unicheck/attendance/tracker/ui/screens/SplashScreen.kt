package com.Unicheck.attendance.tracker.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Unicheck.attendance.tracker.R
import com.Unicheck.attendance.tracker.ui.theme.UcPrimaryDarker
import com.Unicheck.attendance.tracker.ui.theme.UcTextOnPrimary
import com.Unicheck.attendance.tracker.ui.theme.UcTheme
import com.Unicheck.attendance.tracker.ui.theme.UniCheckTheme

/**
 * Compose replacement for res/layout/activity_splash.xml (Phase 3 Material 3
 * migration — see docs/MIGRATION_PLAN.md). UI ONLY — SplashActivity's
 * session-check and routing logic are unchanged.
 */
@Composable
fun SplashScreen() {
    val ucColors = UcTheme.colors
    val startColor = ucColors.gradientStart
    val endColor = UcPrimaryDarker

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(startColor, endColor)))
            .windowInsetsPadding(WindowInsets.systemBars),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Subtle halo container framing the logo card
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(42.dp)),
                contentAlignment = Alignment.Center,
            ) {
                ElevatedCard(
                    shape = RoundedCornerShape(34.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = Color.White),
                    elevation = CardDefaults.elevatedCardElevation(defaultElevation = 10.dp),
                    modifier = Modifier.size(136.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_mark),
                        contentDescription = stringResource(id = R.string.app_name),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(id = R.string.app_name),
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.2.sp,
                ),
                color = UcTextOnPrimary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(id = R.string.app_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = ucColors.onPrimaryMuted,
            )

            Spacer(modifier = Modifier.height(52.dp))

            CircularProgressIndicator(
                color = Color.White,
                trackColor = Color.White.copy(alpha = 0.2f),
                strokeWidth = 3.dp,
                modifier = Modifier.size(32.dp),
            )
        }
    }
}

@Preview(name = "Splash (Light)")
@Composable
private fun SplashLightPreview() {
    UniCheckTheme(darkTheme = false) {
        SplashScreen()
    }
}

@Preview(name = "Splash (Dark)")
@Composable
private fun SplashDarkPreview() {
    UniCheckTheme(darkTheme = true) {
        SplashScreen()
    }
}
