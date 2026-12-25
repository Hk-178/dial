package com.hk.dial.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hk.dial.ui.scale.PerfMode
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.render.backdrops.LayerBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioNavigationBar
import io.github.neoruaa.glasmio.ui.GlasmioTabItem

@Composable
internal fun RootBottomControls(
    tab: DialTab,
    selection: SelectionBarState,
    tabItems: List<GlasmioTabItem<DialTab>>,
    compactProgress: MutableState<Float>,
    contentBackdrop: LayerBackdrop,
    onSelectTab: (DialTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val gpuMode = PerfMode.effective
    AnimatedContent(
        targetState = selection.active && tab != DialTab.Keypad,
        transitionSpec = {
            when {
                gpuMode.minimalAnimations -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                gpuMode.shortTransitions -> fadeIn(tween(120)) togetherWith fadeOut(tween(90))
                else -> (slideInVertically(animationSpec = tween(260)) { it / 2 } + fadeIn(tween(180))) togetherWith
                    (slideOutVertically(animationSpec = tween(220)) { it / 2 } + fadeOut(tween(140)))
            }
        },
        modifier = modifier,
        label = "bottomBarSwap",
    ) { showActionBar ->
        if (showActionBar) {
            when (tab) {
                DialTab.Contacts -> {
                    GlassSurface(
                        modifier = Modifier
                            .padding(horizontal = 16.dp)
                            .padding(bottom = 10.dp)
                            .navigationBarsPadding(),
                        shape = RoundedCornerShape(999.dp),
                        emphasis = GlassEmphasis.Regular,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).clickable(
                                    enabled = selection.count > 0,
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { selection.onFavourite() },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(selection.favouriteIcon, contentDescription = selection.favouriteLabel, size = 22.dp, tint = colors.content.copy(alpha = if (selection.count > 0) 1f else 0.35f))
                            }
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).clickable(
                                    enabled = selection.count > 0,
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { selection.onShare() },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("square.and.arrow.up", contentDescription = "Share", size = 22.dp, tint = colors.content.copy(alpha = if (selection.count > 0) 1f else 0.35f))
                            }
                            Box(
                                modifier = Modifier.size(44.dp).clip(CircleShape).clickable(
                                    enabled = selection.count > 0,
                                    indication = null,
                                    interactionSource = remember { MutableInteractionSource() },
                                ) { selection.onDelete() },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon("trash", contentDescription = "Delete", size = 24.dp, tint = Color(0xFFFF453A).copy(alpha = if (selection.count > 0) 1f else 0.35f))
                            }
                        }
                    }
                }
                DialTab.Recents -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        GlasmioButton(
                            onClick = selection.onDelete,
                            enabled = selection.count > 0,
                            size = GlasmioButtonSize.Large,
                            emphasis = GlassEmphasis.Prominent,
                            destructive = true,
                        ) {
                            SfIcon("trash", contentDescription = "Delete", size = 24.dp, tint = Color.White)
                        }
                    }
                }
                DialTab.Favourites -> {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 16.dp).navigationBarsPadding(),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        GlasmioButton(
                            onClick = selection.onDelete,
                            enabled = selection.count > 0,
                            size = GlasmioButtonSize.Large,
                            emphasis = GlassEmphasis.Prominent,
                            destructive = true,
                        ) {
                            SfIcon("trash", contentDescription = "Remove", size = 24.dp, tint = Color.White)
                        }
                    }
                }
                DialTab.Keypad -> {}
            }
        } else {
            GlasmioNavigationBar(
                items = tabItems,
                selectedKey = tab,
                onSelected = onSelectTab,
                onExpand = {},
                compactProgress = compactProgress,
                compactSize = 44.dp,
                backdrop = contentBackdrop,
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 10.dp)
                    .navigationBarsPadding(),
            )
        }
    }
}
