package com.hk.dial.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon

/** Animated multi-select indicator shared by contact and call rows. */
@Composable
fun SelectionDot(
    selected: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    val colors = LocalGlassColors.current
    val fill by animateColorAsState(
        targetValue = if (selected) colors.accent else colors.container,
        animationSpec = tween(durationMillis = 180),
        label = "selectionDotFill",
    )
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = scaleIn(spring(dampingRatio = 0.6f, stiffness = 700f)) + fadeIn(tween(120)),
            exit = scaleOut(spring(dampingRatio = 0.8f, stiffness = 500f)) +
                fadeOut(spring(stiffness = 500f)),
        ) {
            SfIcon("checkmark", contentDescription = null, size = size * 0.5f, tint = Color.White)
        }
    }
}
