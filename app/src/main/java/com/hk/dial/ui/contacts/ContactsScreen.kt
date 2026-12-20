package com.hk.dial.ui.contacts

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableConfiguration
import io.github.neoruaa.glasmio.scaffold.GlasmioContentUnavailableView
import io.github.neoruaa.glasmio.scaffold.GlasmioPinnedListPage
import com.hk.dial.ui.calls.DockClearance

@Composable
fun ContactsScreen() {
    GlasmioPinnedListPage(
        title = "Contacts",
        subtitle = "0 contacts",
        bottomPadding = DockClearance,
        showScrollBar = false,
    ) {
        item(key = "empty") {
            GlasmioContentUnavailableView(
                GlasmioContentUnavailableConfiguration.empty(
                    text = "No contacts yet",
                    secondaryText = "Your contacts will appear here.",
                    systemName = "person.crop.circle",
                ),
                modifier = Modifier.fillParentMaxHeight(0.6f),
            )
        }
    }
}
