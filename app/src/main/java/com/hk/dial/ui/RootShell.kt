package com.hk.dial.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hk.dial.ui.calls.CallsScreen
import com.hk.dial.ui.components.GlassDock
import com.hk.dial.ui.contacts.ContactsScreen
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.icons.SfSymbol

enum class DialTab(val label: String, val symbol: SfSymbol) {
    Calls("Calls", SfSymbol.Clock),
    Contacts("Contacts", SfSymbol.PersonFilled),
}

@Composable
fun RootShell() {
    var tab by rememberSaveable { mutableStateOf(DialTab.Calls) }
    val compactProgress = remember { mutableStateOf(0f) }

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                Crossfade(
                    targetState = tab,
                    animationSpec = tween(durationMillis = 220),
                    label = "rootTab",
                ) { current ->
                    when (current) {
                        DialTab.Calls -> CallsScreen()
                        DialTab.Contacts -> ContactsScreen()
                    }
                }
            }
        },
        overlayContent = {
            Box(Modifier.fillMaxSize()) {
                GlassDock(
                    selected = tab,
                    onSelected = { tab = it },
                    fabSymbol = if (tab == DialTab.Calls) "circle.grid.3x3.fill" else "plus",
                    fabDescription = if (tab == DialTab.Calls) "Keypad" else "New contact",
                    onFabClick = {},
                    compactProgress = compactProgress,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        },
    )
}
