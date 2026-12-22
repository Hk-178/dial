@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hk.dial.ui.calls

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hk.dial.data.calllog.CallGroup
import com.hk.dial.theme.DialCoral
import com.hk.dial.ui.components.ContactAvatar
import com.hk.dial.ui.components.DialText as Text
import com.hk.dial.ui.components.SelectionDot
import com.hk.dial.util.displayNumber
import com.hk.dial.util.formatCallDate
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioListRow

@Composable
fun CallRow(
    group: CallGroup,
    showTopSeparator: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onInfoClick: () -> Unit,
    resolvedPhotoUri: String? = null,
    resolvedName: String? = null,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    // Prefer live contact name; if contact is gone, fall back to number (not stale cached name).
    val displayNameResolved = resolvedName
    val title = displayNameResolved ?: displayNumber(group.number)
    val rowBackground by animateColorAsState(
        targetValue = if (selected) colors.accent.copy(alpha = 0.14f) else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "callRowSelection",
    )

    GlasmioListRow(
        titleContent = {
            Text(
                text = if (group.count > 1) "$title (${group.count})" else title,
                style = IosTypography.body,
                color = if (group.isMissed) DialCoral else colors.content,
                fontWeight = if (group.isMissed) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        subtitleContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DirectionIcon(group)
                val hasBadges = group.isHd || group.isWifi
                if (hasBadges) {
                    Spacer(Modifier.width(6.dp))
                    if (group.isHd) SmallBadge("HD")
                    if (group.isWifi) {
                        if (group.isHd) Spacer(Modifier.width(4.dp))
                        SmallBadge("Wi-Fi")
                    }
                }
                val region = group.geocodedLocation
                if (!region.isNullOrBlank()) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = region,
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
            }
        },
        leading = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AnimatedVisibility(
                    visible = selectionMode,
                    enter = fadeIn(tween(160)) + expandHorizontally(tween(220), expandFrom = Alignment.Start),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(tween(180), shrinkTowards = Alignment.Start),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SelectionDot(selected = selected)
                        Spacer(Modifier.width(10.dp))
                    }
                }
                ContactAvatar(
                    name = displayNameResolved,
                    number = group.number,
                    photoUri = resolvedPhotoUri ?: group.photoUri,
                    size = 44.dp,
                )
            }
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = formatCallDate(context, group.date),
                    style = IosTypography.footnote,
                    color = colors.secondaryContent,
                )
                Spacer(Modifier.width(4.dp))
                Box(
                    modifier = Modifier.size(32.dp).clickable(onClick = onInfoClick),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("info.circle", contentDescription = "Call details", size = 20.dp, tint = colors.secondaryContent)
                }
            }
        },
        showTopSeparator = showTopSeparator,
        modifier = modifier
            .background(rowBackground)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    )
}

@Composable
private fun DirectionIcon(group: CallGroup) {
    val (symbol, tint) = when {
        group.isMissed -> "arrow.down.left" to DialCoral
        group.isOutgoing -> "arrow.up.right" to LocalGlassColors.current.secondaryContent
        else -> "arrow.down.left" to LocalGlassColors.current.secondaryContent
    }
    SfIcon(symbol, contentDescription = null, size = 12.dp, tint = tint)
}

@Composable
private fun SmallBadge(text: String) {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .clip(CircleShape)
            .background(colors.container)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text = text, style = IosTypography.caption2, color = colors.secondaryContent)
    }
}
