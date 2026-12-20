package com.hk.dial.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.DialTab
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem

@Composable
fun GlassDock(
    selected: DialTab,
    onSelected: (DialTab) -> Unit,
    fabSymbol: String,
    fabDescription: String,
    onFabClick: () -> Unit,
    compactProgress: State<Float>,
    modifier: Modifier = Modifier,
    fabVisible: Boolean = true,
) {
    val items = remember {
        DialTab.entries.map { GlasmioTabItem(it, it.label, it.symbol) }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(
            LocalGlassColors provides LocalGlassColors.current.copy(accent = Color.White),
        ) {
            GlasmioNavigationBar(
                items = items,
                selectedKey = selected,
                onSelected = onSelected,
                onExpand = {},
                compactProgress = compactProgress,
                compactSize = 44.dp,
                modifier = Modifier.width(168.dp),
            )
        }
        Spacer(Modifier.width(10.dp))
        androidx.compose.animation.AnimatedVisibility(visible = fabVisible) {
            DialFab(
                symbol = fabSymbol,
                description = fabDescription,
                onClick = onFabClick,
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

@Composable
fun DialFab(
    symbol: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSurface(
        modifier = modifier.size(58.dp),
        shape = CircleShape,
        emphasis = GlassEmphasis.Prominent,
        navigationSurfaceColor = DialGreen,
        onClick = onClick,
    ) {
        AnimatedContent(
            targetState = symbol,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "fabIcon",
        ) { current ->
            SfIcon(
                current,
                contentDescription = description,
                size = 24.dp,
                tint = Color.White,
            )
        }
    }
}
