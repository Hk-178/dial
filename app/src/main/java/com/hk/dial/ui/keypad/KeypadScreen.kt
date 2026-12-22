@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hk.dial.ui.keypad

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hk.dial.ui.components.DialText as Text
import com.hk.dial.ui.scale.LocalUiScale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.data.calllog.CallLogRepository
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.calls.LastDialed
import com.hk.dial.ui.components.ContactAvatar
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioPopover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

private data class KeyDef(val digit: String, val letters: String = "")

private val keypadRows = listOf(
    listOf(KeyDef("1"), KeyDef("2", "ABC"), KeyDef("3", "DEF")),
    listOf(KeyDef("4", "GHI"), KeyDef("5", "JKL"), KeyDef("6", "MNO")),
    listOf(KeyDef("7", "PQRS"), KeyDef("8", "TUV"), KeyDef("9", "WXYZ")),
    listOf(KeyDef("*"), KeyDef("0", "+"), KeyDef("#")),
)

private val KeySizeMaxBase = 72.dp
private val KeySizeMinBase = 44.dp
private val KeyGapHBase = 20.dp
private val KeyGapVBase = 12.dp
private val NumberAreaHeightBase = 64.dp

/** Height permanently reserved for the suggestion list so it can never move the dialpad. */
private val SuggestionAreaHeightBase = 132.dp

@Composable
fun KeypadScreen(
    onOpenContactsSearch: (String) -> Unit = {},
    onAddContact: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val prefs = remember { context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE) }
    val keypadTonesEnabled = remember { prefs.getBoolean("keypad_tones", true) }
    val hapticsEnabled = remember { prefs.getBoolean("haptics", true) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager }
    val tone = remember {
        val ringerMode = audioManager?.ringerMode
        val dtmfVol = audioManager?.getStreamVolume(AudioManager.STREAM_DTMF)
        val dtmfMax = audioManager?.getStreamMaxVolume(AudioManager.STREAM_DTMF)
        val sysVol = audioManager?.getStreamVolume(AudioManager.STREAM_SYSTEM)
        val sysMax = audioManager?.getStreamMaxVolume(AudioManager.STREAM_SYSTEM)
        val result = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 70) }
        android.util.Log.i(
            "DialKeypadTone",
            "ToneGenerator create ok=${result.isSuccess} stream=STREAM_MUSIC ringerMode=$ringerMode dtmf=$dtmfVol/$dtmfMax system=$sysVol/$sysMax",
            result.exceptionOrNull(),
        )
        result.getOrNull()
    }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { runCatching { tone?.release() } } }
    val scope = rememberCoroutineScope()
    val viewModel = remember { KeypadViewModel(context) }
    LaunchedEffect(Unit) { viewModel.start() }
    val state = viewModel.state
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
        val started = runCatching { tone?.startTone(dtmfTone(ch), 120) ?: false }
        android.util.Log.i(
            "DialKeypadTone",
            "startTone digit=$ch started=${started.getOrDefault(false)} ringerMode=$ringerMode dtmf=$dtmfVol system=$sysVol",
            started.exceptionOrNull(),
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
                            visible = state.number.isNotEmpty(),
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
                        onPick = { viewModel.setNumber(it.number) },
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
                                            if (keypadTonesEnabled) runCatching { tone?.startTone(ToneGenerator.TONE_DTMF_0, 90) }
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
@Composable
private fun GlassCircleButton(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val uiScale = LocalUiScale.current
    val buttonSize = uiScale.u(44.dp, min = 40.dp, max = 52.dp)
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 800f),
        label = "glassCirclePress",
    )
    Box(
        modifier = Modifier
            .size(buttonSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pressed = true
                    waitForUpOrCancellation(pass = PointerEventPass.Initial)
                    pressed = false
                }
            },
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxSize(),
            shape = CircleShape,
            emphasis = GlassEmphasis.Regular,
            onClick = onClick,
        ) {
            SfIcon(
                icon,
                contentDescription = contentDescription,
                size = (buttonSize.value * 0.45f).dp,
                tint = LocalGlassColors.current.content,
            )
        }
    }
}

@Composable
private fun PopoverIconAction(
    icon: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val uiScale = LocalUiScale.current
    val actionSize = uiScale.u(40.dp, min = 36.dp, max = 48.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 800f),
        label = "popoverActionPress",
    )
    Box(
        modifier = Modifier
            .size(actionSize)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        SfIcon(
            icon,
            contentDescription = contentDescription,
            size = (actionSize.value * 0.45f).dp,
            tint = LocalGlassColors.current.accent,
        )
    }
}

@Composable
private fun NumberDisplay(
    number: String,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val uiScale = LocalUiScale.current
    val display = formatDialNumber(number)
    val fontSize = when {
        display.length <= 10 -> uiScale.sp(38.sp, min = 30.sp, max = 44.sp)
        display.length <= 14 -> uiScale.sp(32.sp, min = 26.sp, max = 38.sp)
        display.length <= 18 -> uiScale.sp(26.sp, min = 22.sp, max = 32.sp)
        else -> uiScale.sp(22.sp, min = 18.sp, max = 28.sp)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(uiScale.h(NumberAreaHeightBase, min = 56.dp, max = 84.dp))
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap,
                onLongClick = onLongPress,
            )
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        val style = IosTypography.largeTitle.copy(fontSize = fontSize, fontWeight = FontWeight.Normal)
        if (selected && display.isNotEmpty()) {
            val highlight = LocalGlassColors.current.accent.copy(alpha = 0.35f)
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(background = highlight)) { append(display) }
                },
                style = style,
                color = LocalGlassColors.current.content,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        } else {
            Text(
                text = display.ifEmpty { " " },
                style = style,
                color = LocalGlassColors.current.content,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

@Composable
private fun KeyCircle(
    digit: String,
    letters: String,
    size: Dp,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    GlassSurface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        emphasis = GlassEmphasis.Regular,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = digit,
                style = IosTypography.title1.copy(fontSize = (size.value * 0.47f).sp, fontWeight = FontWeight.Normal),
                color = colors.content,
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    style = IosTypography.caption2.copy(
                        fontSize = (size.value * 0.14f).coerceIn(8f, 10f).sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                    ),
                    color = colors.secondaryContent,
                )
            } else if (digit == "0") {
                Text(
                    text = "+",
                    style = IosTypography.caption2.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    color = colors.secondaryContent,
                )
            }
        }
    }
}

/** Backspace with press-and-hold repeat that accelerates, then clears everything. */
@Composable
private fun BackspaceButton(
    visible: Boolean,
    size: Dp,
    onBackspace: () -> Boolean,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    val hapticsEnabled = remember { context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE).getBoolean("haptics", true) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(pressed, interaction) {
        if (!pressed) return@LaunchedEffect
        delay(420)
        if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        val start = SystemClock.uptimeMillis()
        var interval = 95L
        while (true) {
            if (!onBackspace()) break
            if (SystemClock.uptimeMillis() - start >= 1400L) {
                onClear()
                break
            }
            delay(interval)
            interval = (interval * 0.8f).toLong().coerceAtLeast(30L)
        }
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
        exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.8f),
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = { onBackspace() },
                    onLongClick = {},
                ),
            contentAlignment = Alignment.Center,
        ) {
            SfIcon(
                "delete.left",
                contentDescription = "Backspace",
                size = size * 0.4f,
                tint = LocalGlassColors.current.content,
            )
        }
    }
}

@Composable
private fun SuggestionCard(
    number: String,
    matches: List<T9Match>,
    onPick: (T9Match) -> Unit,
    onMore: () -> Unit,
    onAdd: () -> Unit,
) {
    AnimatedVisibility(
        visible = number.isNotEmpty(),
        enter = fadeIn(tween(160)) +
            slideInVertically(animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f), initialOffsetY = { -32 }) +
            scaleIn(animationSpec = spring(dampingRatio = 0.7f, stiffness = 500f), initialScale = 0.92f),
        exit = fadeOut(spring(stiffness = Spring.StiffnessMediumLow)) +
            scaleOut(spring(dampingRatio = 0.75f, stiffness = 420f), targetScale = 0.94f) +
            slideOutVertically(spring(dampingRatio = 0.75f, stiffness = 420f)) { -it / 4 },
    ) {
        GlasmioGroupedList(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        ) {
            val top = matches.take(1)
            if (top.isNotEmpty()) {
                top.forEachIndexed { index, match ->
                    GlasmioListRow(
                        title = match.contact.name,
                        subtitle = match.number,
                        showTopSeparator = index > 0,
                        leading = {
                            ContactAvatar(name = match.contact.name, number = match.number, photoUri = match.contact.photoUri, size = 34.dp)
                        },
                        onClick = { onPick(match) },
                    )
                }
                GlasmioListRow(
                    title = "Search for \"$number\"",
                    systemName = "magnifyingglass",
                    showTopSeparator = true,
                    onClick = onMore,
                )
            } else {
                GlasmioListRow(
                    title = "Add to contacts",
                    subtitle = number,
                    systemName = "person.badge.plus",
                    showTopSeparator = false,
                    onClick = onAdd,
                )
                GlasmioListRow(
                    title = "Search for \"$number\"",
                    systemName = "magnifyingglass",
                    showTopSeparator = true,
                    onClick = onMore,
                )
            }
        }
    }
}

private fun formatDialNumber(raw: String): String {
    val country = Locale.getDefault().country.ifBlank { "US" }
    val formatted = runCatching { android.telephony.PhoneNumberUtils.formatNumber(raw, country) }.getOrNull()
    return formatted?.takeIf { it.isNotBlank() } ?: raw
}

private fun readClipboardDigits(context: Context): String = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@runCatching ""
    val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    text.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
}.getOrDefault("")

private fun copyNumber(context: Context, number: String) {
    if (number.isEmpty()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Phone number", number))
}

private fun openNewContact(context: Context, number: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_INSERT)
        .setType("vnd.android.cursor.dir/contact")
        .putExtra("phone", number)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

private fun dtmfTone(digit: Char): Int = when (digit) {
    '1' -> ToneGenerator.TONE_DTMF_1
    '2' -> ToneGenerator.TONE_DTMF_2
    '3' -> ToneGenerator.TONE_DTMF_3
    '4' -> ToneGenerator.TONE_DTMF_4
    '5' -> ToneGenerator.TONE_DTMF_5
    '6' -> ToneGenerator.TONE_DTMF_6
    '7' -> ToneGenerator.TONE_DTMF_7
    '8' -> ToneGenerator.TONE_DTMF_8
    '9' -> ToneGenerator.TONE_DTMF_9
    '0' -> ToneGenerator.TONE_DTMF_0
    '*' -> ToneGenerator.TONE_DTMF_S
    else -> ToneGenerator.TONE_DTMF_P
}
