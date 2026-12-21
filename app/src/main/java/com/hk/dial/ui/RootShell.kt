package com.hk.dial.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.ui.calls.CallsScreen
import com.hk.dial.ui.components.GlassPillBar
import com.hk.dial.ui.components.GlassPillBarItem
import com.hk.dial.ui.contacts.ContactsScreen
import com.hk.dial.ui.favourites.FavouritesScreen
import com.hk.dial.ui.keypad.KeypadScreen
import com.hk.dial.ui.settings.SettingsScreen
import com.hk.dial.ui.detail.ContactDetailArgs
import com.hk.dial.ui.detail.ContactDetailScreen
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop

enum class DialTab(val label: String, val activeIcon: String, val inactiveIcon: String) {
    Favourites("Favourites", activeIcon = "star.fill", inactiveIcon = "star"),
    Recents("Recents", activeIcon = "clock.fill", inactiveIcon = "clock"),
    Contacts("Contacts", activeIcon = "person.2.fill", inactiveIcon = "person.2"),
    Keypad("Keypad", activeIcon = "circle.grid.3x3.fill", inactiveIcon = "circle.grid.3x3"),
}

data class SelectionBarState(
    val active: Boolean = false,
    val count: Int = 0,
    val canFavourite: Boolean = false,
    val favouriteLabel: String = "Favourite",
    val favouriteIcon: String = "star",
    val onFavourite: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

private const val PREFS = "dial_prefs"
private const val KEY_LAST_TAB = "last_tab"

@Composable
fun RootShell() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(DialTab.Keypad) }
    var contactsSearchPrefill by remember { mutableStateOf<String?>(null) }
    var selection by remember { mutableStateOf(SelectionBarState()) }
    var showSettings by remember { mutableStateOf(false) }
    var detail by remember { mutableStateOf<ContactDetailArgs?>(null) }
    val contentBackdrop = rememberLayerBackdrop()

    fun selectTab(next: DialTab) {
        if (selection.active) return
        tab = next
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LAST_TAB, next.name).apply()
    }

    BackHandler(enabled = detail != null || showSettings || selection.active || tab != DialTab.Keypad) {
        when {
            detail != null -> detail = null
            showSettings -> showSettings = false
            selection.active -> { selection = SelectionBarState() }
            tab != DialTab.Keypad -> tab = DialTab.Keypad
        }
    }

    val tabItems = remember(tab) {
        DialTab.entries.map {
            GlassPillBarItem(
                key = it,
                label = it.label,
                icon = if (it == tab) it.activeIcon else it.inactiveIcon,
            )
        }
    }

    GlasmioBackdropHost(
        sampledColor = Color.Black,
        modifier = Modifier.fillMaxSize(),
        overlayContent = {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .layerBackdrop(contentBackdrop),
                ) {
                    Crossfade(
                        targetState = tab,
                        animationSpec = tween(durationMillis = 220),
                        label = "rootTab",
                    ) { current ->
                        when (current) {
                            DialTab.Favourites -> FavouritesScreen(onSelectionChanged = { selection = it }, onOpenContact = { n, num, p -> detail = ContactDetailArgs(n, num, p) })
                            DialTab.Recents -> CallsScreen(onSelectionChanged = { selection = it }, onOpenSettings = { showSettings = true }, onOpenContact = { n, num, p -> detail = ContactDetailArgs(n, num, p) })
                            DialTab.Contacts -> ContactsScreen(
                                prefillQuery = contactsSearchPrefill,
                                onPrefillConsumed = { contactsSearchPrefill = null },
                                onSelectionChanged = { selection = it },
                            )
                            DialTab.Keypad -> KeypadScreen(
                                onOpenContactsSearch = { query ->
                                    contactsSearchPrefill = query
                                    selectTab(DialTab.Contacts)
                                },
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = selection.active && tab != DialTab.Keypad,
                    transitionSpec = {
                        (slideInVertically(animationSpec = tween(300)) { it } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(animationSpec = tween(260)) { it } + fadeOut(tween(180)))
                    },
                    modifier = Modifier.align(Alignment.BottomCenter),
                    label = "bottomBarSwap",
                ) { showActionBar ->
                    if (showActionBar) {
                        val actions = when (tab) {
                            DialTab.Contacts -> listOf(
                                GlassPillBarItem("fav", selection.favouriteLabel, selection.favouriteIcon, enabled = selection.count > 0),
                                GlassPillBarItem("share", "Share", "square.and.arrow.up", enabled = selection.count > 0),
                                GlassPillBarItem("delete", "Delete", "trash", enabled = selection.count > 0, tint = Color(0xFFFF6A67)),
                            )
                            DialTab.Recents -> listOf(
                                GlassPillBarItem("delete", "Delete", "trash", enabled = selection.count > 0, tint = Color(0xFFFF6A67)),
                            )
                            DialTab.Favourites -> listOf(
                                GlassPillBarItem("remove", "Remove", "star.slash", enabled = selection.count > 0, tint = Color(0xFFFF6A67)),
                            )
                            DialTab.Keypad -> emptyList()
                        }
                        GlassPillBar(
                            items = actions,
                            selectedKey = null,
                            onItemClick = { key ->
                                when (key) {
                                    "fav" -> selection.onFavourite()
                                    "share" -> selection.onShare()
                                    "delete", "remove" -> selection.onDelete()
                                }
                            },
                            itemWidth = 90.dp,
                        )
                    } else {
                        GlassPillBar(
                            items = tabItems,
                            selectedKey = tab,
                            onItemClick = { selectTab(it) },
                            itemWidth = 72.dp,
                        )
                    }
                }

                if (showSettings) {
                    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Color.Black)) {
                        SettingsScreen(onBack = { showSettings = false })
                    }
                }
                val d = detail
                if (d != null) {
                    ContactDetailScreen(args = d, onBack = { detail = null })
                }
            }
        },
    )
}
