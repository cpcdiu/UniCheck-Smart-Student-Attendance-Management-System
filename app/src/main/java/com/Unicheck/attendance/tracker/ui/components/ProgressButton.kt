package com.Unicheck.attendance.tracker.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Unicheck.attendance.tracker.ui.theme.UcPrimaryDarker
import com.Unicheck.attendance.tracker.ui.theme.UcTheme

enum class ProgressButtonState { Idle, Loading, Success }

/**
 * A full-width button that becomes a round progress indicator while work runs,
 * then turns green with a check icon when it succeeds. The width change is
 * animated so the button shrinks into the spinner instead of swapping out.
 */
@Composable
fun ProgressButton(
    text: String,
    state: ProgressButtonState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ucColors = UcTheme.colors
    val successColor = ucColors.present
    val successContent = if (ucColors.isDark) UcPrimaryDarker else Color.White

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
        contentAlignment = Alignment.Center,
    ) {
        val fullWidth = maxWidth
        val loading = state != ProgressButtonState.Idle
        val width by animateDpAsState(
            targetValue = if (loading) 56.dp else fullWidth,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
            label = "buttonWidth",
        )
        val radius by animateDpAsState(
            targetValue = if (loading) 28.dp else 18.dp,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
            label = "buttonRadius",
        )
        val container by animateColorAsState(
            targetValue = if (state == ProgressButtonState.Success) successColor
                          else MaterialTheme.colorScheme.primary,
            label = "buttonColor",
        )
        val contentColor = if (state == ProgressButtonState.Success) successContent
                           else MaterialTheme.colorScheme.onPrimary
        Button(
            onClick = onClick,
            enabled = state == ProgressButtonState.Idle,
            shape = RoundedCornerShape(radius),
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = container,
                contentColor = contentColor,
                disabledContainerColor = container,
                disabledContentColor = contentColor,
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .width(width)
                .height(56.dp),
        ) {
            AnimatedContent(targetState = state, label = "buttonContent") { current ->
                when (current) {
                    ProgressButtonState.Idle -> Text(
                        text = text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    ProgressButtonState.Loading -> CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.5.dp,
                    )
                    ProgressButtonState.Success -> Icon(
                        imageVector = Icons.Filled.Check,
                        contentDescription = "Success",
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
