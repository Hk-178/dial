package com.hk.dial.ui.calls

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage

/** Space reserved for the floating dock so list content can scroll behind it. */
val DockClearance: Dp
    @Composable get() = 58.dp + 14.dp + 10.dp +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

@Composable
fun CallsScreen() {
    GlasmioPinnedListPage(
        title = "Calls",
        bottomPadding = DockClearance,
        showScrollBar = false,
    ) {
        item(key = "empty") {
            GlasmioContentUnavailableView(
                GlasmioContentUnavailableConfiguration.empty(
                    text = "No calls yet",
                    secondaryText = "Your call history will appear here.",
                    systemName = "phone",
                ),
                modifier = Modifier.fillParentMaxHeight(0.6f),
            )
        }
    }
}
