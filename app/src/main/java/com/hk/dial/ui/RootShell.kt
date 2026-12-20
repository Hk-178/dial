package com.hk.dial.ui

import android.content.Context
import android.os.Build
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.hk.dial.ui.calls.CallsScreen
import com.hk.dial.ui.calls.LastDialed
import com.hk.dial.ui.components.GlassDock
import com.hk.dial.ui.contacts.ContactsScreen
import com.hk.dial.ui.keypad.KeypadSheet
import com.hk.dial.ui.keypad.KeypadViewModel
import com.hk.dial.ui.keypad.placeCall
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.glass.render.backdrops.layerBackdrop
import io.github.neoruaa.glasmio.glass.render.backdrops.rememberLayerBackdrop
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog

enum class DialTab(val label: String, val activeSymbol: String, val inactiveSymbol: String) {
    Calls("Calls", activeSymbol = "phone.fill", inactiveSymbol = "phone"),
    Contacts("Contacts", activeSymbol = "person.2.fill", inactiveSymbol = "person.2"),
}

@Composable
fun RootShell() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(DialTab.Calls) }
    var keypadOpen by rememberSaveable { mutableStateOf(false) }
    var sheetDragFraction by remember { mutableFloatStateOf(0f) }
    val keypadViewModel = remember { KeypadViewModel(context) }
    LaunchedEffect(keypadOpen) { if (keypadOpen) keypadViewModel.start() }
    var pendingCallNumber by remember { mutableStateOf<String?>(null) }

    val contentBackdrop = rememberLayerBackdrop()
    val wifiCalling = remember { wifiCallingAvailable(context) }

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
                            DialTab.Calls -> CallsScreen(
                                dialNumber = if (keypadOpen) keypadViewModel.state.number else "",
                                dialMatches = if (keypadOpen) keypadViewModel.state.matches else emptyList(),
                                onDialPick = { match -> keypadViewModel.setNumber(match.number) },
                                onDialInfo = { /* contact detail is M5 */ },
                                onNoMatchAction = { action -> handleNoMatchAction(context, action, keypadViewModel.state.number) },
                            )
                            DialTab.Contacts -> ContactsScreen()
                        }
                    }
                }

                KeypadSheet(
                    visible = keypadOpen,
                    state = keypadViewModel.state,
                    onDigit = keypadViewModel::appendDigit,
                    onBackspace = keypadViewModel::backspace,
                    onClear = keypadViewModel::clear,
                    onDismiss = {
                        keypadOpen = false
                        sheetDragFraction = 0f
                    },
                    onCall = { number ->
                        val target = number.ifBlank { LastDialed.number }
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
                    onDragFractionChanged = { sheetDragFraction = it },
                    backdrop = contentBackdrop,
                    wifiCallingAvailable = wifiCalling,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                val fabScale = when {
                    tab != DialTab.Calls -> 1f
                    keypadOpen -> sheetDragFraction
                    else -> 1f
                }
                val fabVisible = tab != DialTab.Calls || !keypadOpen || sheetDragFraction > 0.01f

                GlassDock(
                    selected = tab,
                    onSelected = { selected ->
                        if (selected != DialTab.Calls) {
                            keypadOpen = false
                            keypadViewModel.clear()
                            sheetDragFraction = 0f
                        }
                        tab = selected
                    },
                    fabSymbol = if (tab == DialTab.Calls) "circle.grid.3x3" else "plus",
                    fabDescription = if (tab == DialTab.Calls) "Keypad" else "New contact",
                    onFabClick = {
                        when (tab) {
                            DialTab.Calls -> {
                                if (keypadOpen) {
                                    keypadOpen = false
                                    sheetDragFraction = 0f
                                } else {
                                    keypadOpen = true
                                    sheetDragFraction = 0f
                                }
                            }
                            DialTab.Contacts -> { /* M4 */ }
                        }
                    },
                    fabVisible = fabVisible,
                    fabScale = fabScale,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )

                val pending = pendingCallNumber
                if (pending != null) {
                    val accounts = availableCallAccounts(context)
                    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                    GlasmioAlertDialog(
                        visible = true,
                        title = "Choose SIM",
                        onDismissRequest = { pendingCallNumber = null },
                        buttons = accounts.mapIndexed { index, handle ->
                            val label = runCatching {
                                telecom?.getPhoneAccount(handle)?.label?.toString()
                            }.getOrNull()?.takeIf { it.isNotBlank() } ?: "SIM ${index + 1}"
                            GlasmioAlertButtonSpec(
                                label = label,
                                onClick = {
                                    pendingCallNumber = null
                                    placeCall(context, pending, handle)
                                },
                            )
                        } + GlasmioAlertButtonSpec(
                            "Cancel",
                            onClick = { pendingCallNumber = null },
                            role = GlasmioAlertButtonRole.Cancel,
                        ),
                    )
                }
            }
        },
    )
}

private fun handleNoMatchAction(context: Context, action: String, number: String) {
    when (action) {
        "video" -> {
            // No in-app video call flow; open dialer intent as safe fallback.
            val intent = android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:${android.net.Uri.encode(number)}"))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
        "new" -> {
            val intent = android.content.Intent(android.content.Intent.ACTION_INSERT)
                .setType("vnd.android.cursor.dir/contact")
                .putExtra("phone", number)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
        "add" -> {
            val intent = android.content.Intent(android.content.Intent.ACTION_INSERT_OR_EDIT)
                .setType("vnd.android.cursor.item/contact")
                .putExtra("phone", number)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }
}

private fun availableCallAccounts(context: Context): List<PhoneAccountHandle> {
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return emptyList()
    return runCatching { telecom.callCapablePhoneAccounts ?: emptyList() }.getOrDefault(emptyList())
}

private fun wifiCallingAvailable(context: Context): Boolean = runCatching {
    Settings.Global.getInt(context.contentResolver, "wfc_ims_enabled", 0) == 1
}.getOrDefault(false)
