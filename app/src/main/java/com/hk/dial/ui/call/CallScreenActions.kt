package com.hk.dial.ui.call

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */

internal data class CallMenuAction(
    val label: String,
    val symbol: String,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * The same GlasmioMenu used in Recents, anchored to its own button. The button
 * sits near the bottom of the call screen, so the menu opens upward.
 */
@Composable
internal fun CallMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<CallMenuAction>,
    enabled: Boolean,
    symbol: String,
    label: String,
    active: Boolean = false,
) {
    GlasmioMenu(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        itemCount = items.size,
        anchor = { open ->
            OngoingCallButton(
                symbol,
                label,
                active = active,
                enabled = enabled,
                onClick = open,
            )
        },
    ) { _, close ->
        items.forEach { item ->
            GlasmioMenuItem(
                title = item.label,
                onClick = {
                    close()
                    item.onClick()
                },
                systemName = item.symbol,
                checked = item.checked,
                enabled = item.enabled,
            )
        }
    }
}

@Composable
internal fun ConferenceTitle(expanded: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier.clickable(enabled = enabled, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DialText(
            text = "Conference call",
            style = IosTypography.largeTitle,
            fontSize = 38.sp,
            color = colors.content,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        SfIcon(
            if (expanded) "chevron.up" else "chevron.down",
            contentDescription = if (expanded) "Collapse conference" else "Expand conference",
            size = 18.dp,
            tint = colors.secondaryContent,
        )
    }
}

/** One line, bold, shrinking from 38sp until it fits. */
@Composable
internal fun ShrinkToFitName(name: String, modifier: Modifier = Modifier) {
    val colors = LocalGlassColors.current
    var fontSize by remember(name) { mutableStateOf(38.sp) }
    BasicText(
        text = name.ifBlank { "Unknown" },
        modifier = modifier,
        style = IosTypography.largeTitle.copy(
            color = colors.content,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Visible,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize.value > 20f) {
                fontSize = (fontSize.value - 2f).coerceAtLeast(20f).sp
            }
        },
    )
}

@Composable
internal fun VowifiBadge() {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        DialText("VoWiFi", style = IosTypography.caption2, fontSize = 10.sp, color = colors.secondaryContent)
    }
}

@Composable
internal fun OngoingCallButton(
    symbol: String,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier.width(72.dp).alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(
            modifier = Modifier.size(70.dp),
            shape = CircleShape,
            emphasis = if (active) GlassEmphasis.Prominent else GlassEmphasis.Regular,
            enabled = enabled,
            onClick = onClick,
        ) {
            SfIcon(symbol, contentDescription = label, size = 26.dp, tint = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        DialText(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 14.sp,
            color = colors.secondaryContent,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * Ongoing/incoming background: a custom wallpaper stays sharp; otherwise the
 * contact photo is heavily blurred, or a seeded blurred texture is generated.
 */
