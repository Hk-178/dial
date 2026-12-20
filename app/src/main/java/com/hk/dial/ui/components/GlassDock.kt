package com.hk.dial.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.DialTab
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon

@Composable
fun GlassDock(
    selected: DialTab,
    onSelected: (DialTab) -> Unit,
    fabSymbol: String,
    fabDescription: String,
    onFabClick: () -> Unit,
    fabVisible: Boolean = true,
    fabScale: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(if (fabVisible) 1f else 0f) }
    LaunchedEffect(fabVisible, fabScale) {
        val target = if (fabVisible) fabScale.coerceIn(0f, 1f) else 0f
        scale.animateTo(target, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            shape = RoundedCornerShape(30.dp),
            emphasis = GlassEmphasis.Regular,
            modifier = Modifier.height(58.dp),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                DialTab.entries.forEach { tab ->
                    val active = tab == selected
                    DockTabItem(
                        label = tab.label,
                        symbol = if (active) tab.activeSymbol else tab.inactiveSymbol,
                        active = active,
                        onClick = { onSelected(tab) },
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Box(
            modifier = Modifier
                .size(58.dp)
                .scale(scale.value),
            contentAlignment = Alignment.Center,
        ) {
            if (scale.value > 0.01f) {
                GlassSurface(
                    modifier = Modifier.size(58.dp),
                    shape = CircleShape,
                    emphasis = GlassEmphasis.Prominent,
                    navigationSurfaceColor = DialGreen,
                    onClick = onFabClick,
                ) {
                    AnimatedContent(
                        targetState = fabSymbol,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "fabIcon",
                    ) { current ->
                        SfIcon(
                            current,
                            contentDescription = fabDescription,
                            size = 24.dp,
                            tint = Color.White,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))
    }
}

@Composable
private fun DockTabItem(
    label: String,
    symbol: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val interaction = remember { MutableInteractionSource() }
    val highlight = if (active) colors.container.copy(alpha = 0.28f) else Color.Transparent
    Column(
        modifier = Modifier
            .width(78.dp)
            .height(50.dp)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 32.dp),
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
                tint = if (active) colors.content else colors.secondaryContent,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = IosTypography.caption2.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = if (active) colors.content else colors.secondaryContent,
            maxLines = 1,
        )
    }
}
