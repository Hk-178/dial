package com.hk.dial.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.os.Build
import android.telephony.SubscriptionManager
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.ui.calls.CallsScreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.GlassDock
import com.hk.dial.ui.contacts.ContactsScreen
import com.hk.dial.ui.keypad.KeypadSheet
import com.hk.dial.ui.keypad.KeypadViewModel
import com.hk.dial.ui.keypad.placeCall
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.icons.SfSymbol

enum class DialTab(val label: String, val symbol: SfSymbol) {
    Calls("Calls", SfSymbol.Clock),
    Contacts("Contacts", SfSymbol.PersonFilled),
}

@Composable
fun RootShell() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(DialTab.Calls) }
    val compactProgress = remember { mutableStateOf(0f) }
    var keypadOpen by rememberSaveable { mutableStateOf(false) }
    val keypadViewModel = remember { KeypadViewModel(context) }
    LaunchedEffect(keypadOpen) { if (keypadOpen) keypadViewModel.start() }
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }

    val contentBackdrop = rememberLayerBackdrop()

    GlasmioBackdropHost(
        sampledColor = Color.Black,
        modifier = Modifier.fillMaxSize(),
        overlayContent = {
            Box(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(contentBackdrop),
                ) {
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

                AnimatedVisibility(
                    visible = keypadOpen,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(180)),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(120)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = DockClearance),
                ) {
                    KeypadSheet(
                        state = keypadViewModel.state,
                        onDigit = keypadViewModel::appendDigit,
                        onBackspace = keypadViewModel::backspace,
                        onClear = keypadViewModel::clear,
                        onDismiss = { keypadOpen = false },
                        onPickMatch = { match -> keypadViewModel.setNumber(match.number) },
                        onCall = { number ->
                            val target = number.ifBlank { com.hk.dial.ui.calls.LastDialed.number }
                            if (target.isBlank()) return@KeypadSheet
                            if (number.isBlank()) {
                                keypadViewModel.setNumber(target)
                            }
                            val handles = availableCallAccounts(context)
                            if (handles.size > 1) {
                                pendingCallNumber = target
                            } else {
                                placeCall(context, target, handles.firstOrNull())
                            }
                        },
                        backdrop = contentBackdrop,
                    )
                }

                GlassDock(
                    selected = tab,
                    onSelected = { tab = it },
                    fabSymbol = if (tab == DialTab.Calls) "circle.grid.3x3.fill" else "plus",
                    fabDescription = if (tab == DialTab.Calls) "Keypad" else "New contact",
                    onFabClick = {
                        when (tab) {
                            DialTab.Calls -> keypadOpen = !keypadOpen
                            DialTab.Contacts -> { /* M4 */ }
                        }
                    },
                    fabVisible = !(tab == DialTab.Calls && keypadOpen),
                    compactProgress = compactProgress,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                val pending = pendingCallNumber
                if (pending != null) {
                    val accounts = availableCallAccounts(context)
                    val telecom = context.getSystemService(android.content.Context.TELECOM_SERVICE) as? TelecomManager
                    io.github.neoruaa.glasmio.ui.GlasmioAlertDialog(
                        visible = true,
                        title = "Choose SIM",
                        onDismissRequest = { pendingCallNumber = null },
                        buttons = accounts.mapIndexed { index, handle ->
                            val label = runCatching {
                                telecom?.getPhoneAccount(handle)?.label?.toString()
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "SIM ${index + 1}"
                            io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec(
                                label = label,
                                onClick = {
                                    pendingCallNumber = null
                                    placeCall(context, pending, handle)
                                },
                            )
                        } + io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec(
                            "Cancel",
                            onClick = { pendingCallNumber = null },
                            role = io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole.Cancel,
                        ),
                    )
                }
            }
        },
    )
}

private fun availableCallAccounts(context: android.content.Context): List<PhoneAccountHandle> {
    val telecom = context.getSystemService(android.content.Context.TELECOM_SERVICE) as? TelecomManager ?: return emptyList()
    return runCatching { telecom.callCapablePhoneAccounts ?: emptyList() }.getOrDefault(emptyList())
}
