package com.Unicheck.attendance.tracker.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

/** Moving highlight that sweeps across placeholder blocks while data loads. */
@Composable
fun shimmerBrush(): Brush {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val x by transition.animateFloat(
        initialValue = -600f,
        targetValue = 1200f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerX",
    )
    val base = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
    val highlight = MaterialTheme.colorScheme.surface
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(x, 0f),
        end = Offset(x + 600f, 0f),
    )
}

@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, radius: Int = 14) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius.dp))
            .background(shimmerBrush()),
    )
}

/**
 * Placeholder matching the teacher dashboard outline (hero, sync card,
 * quick actions, section header, and class rows) so the crossfade handoff
 * does not jump.
 */
@Composable
fun SkeletonDashboard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
    ) {
        SkeletonBlock(Modifier.fillMaxWidth().height(152.dp), radius = 24)
        Spacer(Modifier.height(16.dp))
        SkeletonBlock(Modifier.fillMaxWidth().height(124.dp), radius = 20)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SkeletonBlock(Modifier.weight(1f).height(52.dp), radius = 16)
            SkeletonBlock(Modifier.weight(1f).height(52.dp), radius = 16)
        }
        Spacer(Modifier.height(24.dp))
        SkeletonBlock(Modifier.fillMaxWidth(0.4f).height(20.dp), radius = 8)
        Spacer(Modifier.height(14.dp))
        repeat(4) {
            SkeletonBlock(Modifier.fillMaxWidth().height(80.dp), radius = 20)
            Spacer(Modifier.height(12.dp))
        }
    }
}
