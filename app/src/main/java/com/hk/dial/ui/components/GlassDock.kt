package com.hk.dial.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon

data class GlassPillBarItem<T>(
    val key: T,
    val label: String,
    val icon: String,
    val contentDescription: String = label,
    val tint: Color? = null,
    val enabled: Boolean = true,
)

@Composable
fun <T> GlassPillBar(
    items: List<GlassPillBarItem<T>>,
    selectedKey: T?,
    onItemClick: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemWidth: Dp = 72.dp,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(30.dp),
            emphasis = GlassEmphasis.Regular,
            modifier = Modifier.height(62.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.forEach { item ->
                    val active = item.key == selectedKey
                    PillBarItem(
                        label = item.label,
                        symbol = item.icon,
                        active = active,
                        enabled = item.enabled,
                        tint = item.tint,
                        itemWidth = itemWidth,
                        onClick = { if (item.enabled) onItemClick(item.key) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PillBarItem(
    label: String,
    symbol: String,
    active: Boolean,
    enabled: Boolean,
    tint: Color?,
    itemWidth: Dp,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val interaction = remember { MutableInteractionSource() }
    val contentTint = tint ?: if (active) colors.content else colors.secondaryContent
    val alpha = if (enabled) 1f else 0.45f
    Column(
        modifier = Modifier
            .width(itemWidth)
            .height(54.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier.size(width = 52.dp, height = 32.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (active) {
                GlassSurface(
                    modifier = Modifier.matchParentSize(),
                    shape = RoundedCornerShape(16.dp),
                    emphasis = GlassEmphasis.Regular,
                    navigationSurfaceColor = Color.White.copy(alpha = 0.10f),
                ) { Box(Modifier.size(1.dp)) }
            }
            SfIcon(
                symbol,
                contentDescription = label,
                size = 22.dp,
                tint = contentTint.copy(alpha = alpha),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = IosTypography.caption2.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = contentTint.copy(alpha = alpha),
            maxLines = 1,
        )
    }
}
