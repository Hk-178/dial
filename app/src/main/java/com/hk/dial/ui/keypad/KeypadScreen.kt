@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hk.dial.ui.keypad

import android.content.Context
import android.media.AudioManager
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import com.hk.dial.ui.scale.LocalUiScale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.hk.dial.data.calllog.CallLogRepository
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.calls.LastDialed
import com.hk.dial.ui.components.DialTonePlayer
import io.github.neoruaa.glasmio.core.LocalGlassColors
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioPopover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val KeySizeMaxBase = 72.dp
private val KeySizeMinBase = 44.dp
private val KeyGapHBase = 20.dp
private val KeyGapVBase = 12.dp
internal val NumberAreaHeightBase = 64.dp

/** Height permanently reserved for the suggestion list so it can never move the dialpad. */
private val SuggestionAreaHeightBase = 132.dp

@Composable
fun KeypadScreen(
    onOpenContactsSearch: (String) -> Unit = {},
    onAddContact: (String) -> Unit = {},
    onOpenContact: (contactId: Long, number: String) -> Unit = { _, _ -> },
    prefillNumber: String? = null,
    onPrefillConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE) }
    val keypadTonesEnabled = remember { prefs.getBoolean("keypad_tones", true) }
    val hapticsEnabled = remember { prefs.getBoolean("haptics", true) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val scope = rememberCoroutineScope()
    val viewModel = remember { KeypadViewModel(context) }
    LaunchedEffect(Unit) { viewModel.start() }
    // tel: intents prefill the number but never place the call.
    LaunchedEffect(prefillNumber) {
        if (!prefillNumber.isNullOrBlank()) {
            viewModel.setNumber(prefillNumber)
            onPrefillConsumed()
        }
    }
    val state = viewModel.state
    // Keep typed input across tab switches; RootShell's SaveableStateHolder restores it.
    var savedNumber by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(state.number) { savedNumber = state.number }
    LaunchedEffect(savedNumber) {
        val saved = savedNumber
        if (saved != null && saved != state.number) viewModel.setNumber(saved)
    }
    var pendingNumber by remember { mutableStateOf<String?>(null) }
    // Plain-text selection state: no input chrome, just a highlight plus actions.
    var selecting by remember { mutableStateOf(false) }
    // Clipboard is re-read on resume and after in-app copy/cut, so the paste affordance
    // reflects the current clipboard instead of the one at first composition.
    var clipboardRefresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { clipboardRefresh++ }
    val clipboardDigits = remember(clipboardRefresh) { readClipboardDigits(context) }

    fun playKeyFeedback(digit: String) {
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (!keypadTonesEnabled) return
        val ch = digit.firstOrNull() ?: return
        val ringerMode = audioManager?.ringerMode
        val dtmfVol = audioManager?.getStreamVolume(AudioManager.STREAM_DTMF)
        val sysVol = audioManager?.getStreamVolume(AudioManager.STREAM_SYSTEM)
        if (ringerMode == AudioManager.RINGER_MODE_SILENT || ringerMode == AudioManager.RINGER_MODE_VIBRATE) {
            android.util.Log.i("DialKeypadTone", "skip tone: ringerMode=$ringerMode dtmf=$dtmfVol system=$sysVol")
            return
        }
        val started = DialTonePlayer.start(ch, 120)
        android.util.Log.i(
            "DialKeypadTone",
            "startTone digit=$ch started=$started ringerMode=$ringerMode dtmf=$dtmfVol system=$sysVol",
        )
    }

    Box(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = DockClearance),
        ) {
            // Three zones:
            // 1. top: add-contact action + number display (below the status bar),
            // 2. suggestions: reserved height, only its content animates,
            // 3. bottom: dialpad + call/backspace anchored above the navigation bar.
            // The flexible spacer only ever absorbs the suggestions, never the dialpad.
            val uiScale = LocalUiScale.current
            val keyGapH = uiScale.w(KeyGapHBase, min = 12.dp, max = 28.dp)
            val keyGapV = uiScale.h(KeyGapVBase, min = 8.dp, max = 18.dp)
            val numberAreaHeight = uiScale.h(NumberAreaHeightBase, min = 56.dp, max = 84.dp)
            val suggestionAreaHeight = uiScale.h(SuggestionAreaHeightBase, min = 96.dp, max = 170.dp)
            val topZoneHeight = uiScale.h(44.dp, min = 40.dp, max = 56.dp) + uiScale.h(8.dp, min = 6.dp, max = 12.dp) + numberAreaHeight
            val keypadFixed = keyGapV * 3 + uiScale.h(12.dp, min = 8.dp, max = 16.dp)
            val keySizeByHeight = ((maxHeight - topZoneHeight - suggestionAreaHeight - keypadFixed) / 5)
            val keySizeByWidth = ((maxWidth - keyGapH * 2) / 3)
            val keySize = minOf(keySizeByHeight, keySizeByWidth)
                .coerceIn(uiScale.u(KeySizeMinBase, min = 44.dp, max = 56.dp), uiScale.u(KeySizeMaxBase, min = 64.dp, max = 84.dp))

            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        Modifier.fillMaxWidth().height(uiScale.h(44.dp, min = 40.dp, max = 56.dp)),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedVisibility(
                            visible = clipboardDigits.isNotEmpty(),
                            enter = fadeIn(tween(150)) +
                                expandHorizontally(spring(dampingRatio = 1f, stiffness = 500f), expandFrom = Alignment.End),
                            exit = fadeOut(tween(120)) +
                                shrinkHorizontally(spring(dampingRatio = 1f, stiffness = 500f), shrinkTowards = Alignment.End),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                GlassCircleButton(
                                    icon = "doc.on.clipboard",
                                    contentDescription = "Paste number",
                                    onClick = { viewModel.setNumber(state.number + clipboardDigits) },
                                )
                                // The gap lives inside the animated content, so it grows and
                                // shrinks with the button instead of snapping in first.
                                Spacer(Modifier.width(uiScale.w(8.dp, min = 6.dp, max = 12.dp)))
                            }
                        }
                        AnimatedVisibility(
                            // A saved number already has an info page; only offer
                            // "add to contacts" when nothing matched.
                            visible = state.number.isNotEmpty() && state.matches.isEmpty(),
                            enter = fadeIn(tween(150)) +
                                expandHorizontally(spring(dampingRatio = 1f, stiffness = 500f), expandFrom = Alignment.End),
                            exit = fadeOut(tween(120)) +
                                shrinkHorizontally(spring(dampingRatio = 1f, stiffness = 500f), shrinkTowards = Alignment.End),
                        ) {
                            GlassCircleButton(
                                icon = "person.badge.plus",
                                contentDescription = "Add to contacts",
                                onClick = { onAddContact(state.number) },
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    GlasmioPopover(
                        visible = selecting,
                        onDismissRequest = { selecting = false },
                        adaptToSheet = false,
                        anchor = {
                            NumberDisplay(
                                number = state.number,
                                selected = selecting,
                                onTap = { if (selecting) selecting = false },
                                onLongPress = {
                                    if (state.number.isEmpty()) {
                                        // Empty state: paste the current clipboard number.
                                        val digits = readClipboardDigits(context)
                                        if (digits.isNotEmpty()) viewModel.setNumber(digits)
                                    } else {
                                        // With text: select it and offer copy/cut.
                                        selecting = true
                                    }
                                },
                            )
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PopoverIconAction("scissors", "Cut") {
                                copyNumber(context, state.number)
                                clipboardRefresh++
                                viewModel.clear()
                                selecting = false
                            }
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(LocalGlassColors.current.separator.copy(alpha = 0.6f))
                            )
                            PopoverIconAction("doc.on.doc", "Copy") {
                                copyNumber(context, state.number)
                                clipboardRefresh++
                                selecting = false
                            }
                        }
                    }
                }

                // Suggestions zone: fixed reservation, animated card inside. Because the
                // dialpad lives in its own bottom zone, showing/hiding this never moves it.
                Spacer(Modifier.weight(0.35f))

                Box(
                    modifier = Modifier.fillMaxWidth().height(suggestionAreaHeight),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    SuggestionCard(
                        number = if (selecting) "" else state.number,
                        matches = state.matches,
                        onPick = { onOpenContact(it.contact.id, it.number) },
                        onMore = { onOpenContactsSearch(state.number) },
                        onAdd = { onAddContact(state.number) },
                    )
                }

                Spacer(Modifier.height(uiScale.h(8.dp, min = 4.dp, max = 12.dp)))

                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    keypadRows.forEachIndexed { index, row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(keyGapH),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            row.forEach { key ->
                                KeyCircle(
                                    digit = key.digit,
                                    letters = key.letters,
                                    size = keySize,
                                    onClick = {
                                        selecting = false
                                        playKeyFeedback(key.digit)
                                        viewModel.appendDigit(key.digit)
                                    },
                                    onLongClick = when (key.digit) {
                                        "0" -> ({
                                            selecting = false
                                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            if (keypadTonesEnabled) DialTonePlayer.start('0', 90)
                                            viewModel.appendDigit("+")
                                        })
                                        else -> null
                                    },
                                )
                            }
                        }
                        if (index != keypadRows.lastIndex) Spacer(Modifier.height(keyGapV))
                    }

                    Spacer(Modifier.height(uiScale.h(12.dp, min = 8.dp, max = 16.dp)))

                    Row(
                        modifier = Modifier.width(keySize * 3 + keyGapH * 2),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(keySize))

                        Spacer(Modifier.width(keyGapH))

                        Box(Modifier.size(keySize), contentAlignment = Alignment.Center) {
                            Box(
                                modifier = Modifier
                                    .size(keySize)
                                    .clip(CircleShape)
                                    .background(DialGreen)
                                    .clickable {
                                        selecting = false
                                        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (state.number.isBlank()) {
                                            // Empty dialpad: load the last call (incoming or outgoing)
                                            // into the input first, then a second tap places it.
                                            scope.launch {
                                                val last = withContext(Dispatchers.IO) {
                                                    CallLogRepository.get(context).lastNumber()
                                                }
                                                if (last.isBlank()) {
                                                    Toast.makeText(context, "No recent calls", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    LastDialed.number = last
                                                    viewModel.setNumber(last)
                                                }
                                            }
                                            return@clickable
                                        }
                                        val target = state.number
                                        val accounts = availableCallAccounts(context)
                                        if (accounts.size > 1) pendingNumber = target
                                        else placeCall(context, target, accounts.firstOrNull())
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                SfIcon(
                                    if (wifiCallingAvailable(context)) "phone.badge.waveform.fill" else "phone.fill",
                                    contentDescription = "Call",
                                    size = keySize * 0.42f,
                                    tint = Color.White,
                                )
                            }
                        }

                        Spacer(Modifier.width(keyGapH))

                        Box(Modifier.size(keySize), contentAlignment = Alignment.Center) {
                            BackspaceButton(
                                visible = state.number.isNotEmpty(),
                                size = keySize,
                                onBackspace = {
                                    selecting = false
                                    viewModel.backspace()
                                    viewModel.state.number.isNotEmpty()
                                },
                                onClear = { viewModel.clear() },
                            )
                        }
                    }
                }
            }
        }

        val pending = pendingNumber
        if (pending != null) {
            val accounts = availableCallAccounts(context)
            val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
            GlasmioAlertDialog(
                visible = true,
                title = "Choose SIM",
                onDismissRequest = { pendingNumber = null },
                buttons = accounts.mapIndexed { index, handle ->
                    val label = runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }
                        .getOrNull()?.takeIf { it.isNotBlank() } ?: "SIM ${index + 1}"
                    GlasmioAlertButtonSpec(
                        label = label,
                        onClick = {
                            pendingNumber = null
                            placeCall(context, pending, handle)
                        },
                    )
                } + GlasmioAlertButtonSpec(
                    "Cancel",
                    onClick = { pendingNumber = null },
                    role = GlasmioAlertButtonRole.Cancel,
                ),
            )
        }
    }
}

/** Glass circle with an explicit press-scale animation on top of the glass highlight. */
