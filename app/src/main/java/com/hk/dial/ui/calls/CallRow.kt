package com.hk.dial.ui.calls

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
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
import com.hk.dial.util.displayNumber
import com.hk.dial.util.formatCallDate
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioIconButton

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallRow(
    group: CallGroup,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onInfoClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val title = group.name ?: displayNumber(group.number)
    val titleColor = if (group.isMissed) DialCoral else colors.content

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(68.dp)
            .background(if (selected) colors.container else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selectionMode) {
            SelectionMark(selected = selected)
            Spacer(Modifier.width(10.dp))
        }
        ContactAvatar(
            name = group.name,
            number = group.number,
            photoUri = group.photoUri,
            size = 44.dp,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (group.count > 1) "$title (${group.count})" else title,
                    style = IosTypography.body,
                    color = titleColor,
                    fontWeight = if (group.isMissed) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                DirectionIcon(group = group)
                val hasBadges = group.isHd || group.isWifi
                val region = group.geocodedLocation
                if (hasBadges) {
                    Spacer(Modifier.width(6.dp))
                    if (group.isHd) {
                        SmallBadge("HD")
                    }
                    if (group.isWifi) {
                        if (group.isHd) Spacer(Modifier.width(4.dp))
                        SmallBadge("Wi-Fi")
                    }
                }
                if (!region.isNullOrBlank()) {
                    Spacer(Modifier.width(if (hasBadges) 6.dp else 6.dp))
                    Text(
                        text = region,
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatCallDate(context, group.date),
            style = IosTypography.footnote,
            color = colors.secondaryContent,
        )
        Spacer(Modifier.width(4.dp))
        GlasmioIconButton(onClick = onInfoClick, size = 32.dp) {
            SfIcon("info.circle", contentDescription = "Call details", size = 20.dp, tint = colors.secondaryContent)
        }
    }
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

@Composable
private fun SelectionMark(selected: Boolean) {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else Color.Transparent)
            .then(if (selected) Modifier else Modifier.background(colors.container, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            SfIcon("checkmark", contentDescription = null, size = 12.dp, tint = Color.White)
        }
    }
}
