package com.hk.dial.ui.keypad

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class KeyDef(
    val digit: String,
    val letters: String = "",
    val sub: String = "",
    val subIcon: String? = null,
)

private val keypadRows = listOf(
    listOf(KeyDef("1", subIcon = "recordingtape"), KeyDef("2", "ABC"), KeyDef("3", "DEF")),
    listOf(KeyDef("4", "GHI"), KeyDef("5", "JKL"), KeyDef("6", "MNO")),
    listOf(KeyDef("7", "PQRS"), KeyDef("8", "TUV"), KeyDef("9", "WXYZ")),
    listOf(KeyDef("*", sub = ","), KeyDef("0", "+"), KeyDef("#", sub = ";")),
)

@Composable
fun KeypadSheet(
    visible: Boolean,
    state: KeypadUiState,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onCall: (String) -> Unit,
    onDragFractionChanged: (Float) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalGlassBackdrop.current,
    wifiCallingAvailable: Boolean = false,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val hiddenOffset = with(density) { 560.dp.toPx() }
    val offsetY = remember { Animatable(hiddenOffset) }
    val dismissDistance = with(density) { 280.dp.toPx() }

    LaunchedEffect(visible) {
        if (visible) {
            offsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow))
            onDragFractionChanged(0f)
        } else {
            offsetY.animateTo(hiddenOffset, spring(dampingRatio = 0.92f, stiffness = 420f))
            onDragFractionChanged(0f)
        }
    }

    fun dragFraction(): Float = (offsetY.value / dismissDistance).coerceIn(0f, 1f)

    fun dismiss() {
        scope.launch {
            offsetY.animateTo(hiddenOffset, spring(dampingRatio = 0.92f, stiffness = 420f))
            onDragFractionChanged(0f)
            onDismiss()
        }
    }

    fun settle() {
        scope.launch {
            if (offsetY.value > dismissDistance * 0.35f) {
                dismiss()
            } else {
                offsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 500f))
                onDragFractionChanged(0f)
            }
        }
    }

    if (!visible && offsetY.value >= hiddenOffset - 1f) return

    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val dockReserve = 58.dp + 10.dp + navBottom + 10.dp

    GlassSurface(
        modifier = modifier
            .offset { IntOffset(0, offsetY.value.roundToInt()) }
            .pointerInput(visible) {
                if (!visible) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = { settle() },
                    onDragCancel = { settle() },
                    onVerticalDrag = { _, dragAmount ->
                        scope.launch {
                            val next = (offsetY.value + dragAmount).coerceAtLeast(0f)
                            offsetY.snapTo(next)
                            onDragFractionChanged(dragFraction())
                        }
                    },
                )
            }
            .fillMaxWidth(),
        backdrop = backdrop,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        emphasis = GlassEmphasis.Regular,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .padding(top = 8.dp, bottom = dockReserve),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f))
            )

            Spacer(Modifier.height(14.dp))

            keypadRows.forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    row.forEach { key ->
                        KeyButton(
                            key = key,
                            onClick = {
                                playDtmf(key.digit)
                                onDigit(key.digit)
                            },
                            onLongClick = when (key.digit) {
                                "0" -> ({ onDigit("+") })
                                "*" -> ({ onDigit(",") })
                                else -> null
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp),
                        )
                    }
                }
                if (rowIndex != keypadRows.lastIndex) Spacer(Modifier.height(10.dp))
            }

            Spacer(Modifier.height(14.dp))

            // Bottom row: always 3 keys on same grid.
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Hide keypad
                Box(Modifier.weight(1f).height(52.dp), contentAlignment = Alignment.Center) {
                    GlasmioIconButton(onClick = { dismiss() }, size = 48.dp) {
                        SfIcon(
                            "circle.grid.3x3",
                            contentDescription = "Hide keypad",
                            size = 24.dp,
                            tint = LocalGlassColors.current.content,
                        )
                    }
                }

                // Call
                Box(Modifier.weight(1f).height(52.dp), contentAlignment = Alignment.Center) {
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        emphasis = GlassEmphasis.Prominent,
                        navigationSurfaceColor = DialGreen,
                        onClick = { onCall(state.number) },
                    ) {
                        SfIcon(
                            if (wifiCallingAvailable) "phone.badge.waveform.fill" else "phone.fill",
                            contentDescription = "Call",
                            size = 24.dp,
                            tint = Color.White,
                        )
                    }
                }

                // Backspace (always visible, dimmed when empty)
                Box(Modifier.weight(1f).height(52.dp), contentAlignment = Alignment.Center) {
                    val enabled = state.number.isNotEmpty()
                    GlassSurface(
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        emphasis = GlassEmphasis.Regular,
                        onClick = if (enabled) onBackspace else null,
                        onLongClick = if (enabled) onClear else null,
                    ) {
                        SfIcon(
                            "delete.left",
                            contentDescription = "Backspace",
                            size = 24.dp,
                            tint = LocalGlassColors.current.content.copy(alpha = if (enabled) 1f else 0.35f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyButton(
    key: KeyDef,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    GlassSurface(
        modifier = modifier,
        shape = RoundedCornerShape(26.dp),
        emphasis = GlassEmphasis.Regular,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = key.digit,
                style = IosTypography.title2.copy(fontSize = 28.sp, fontWeight = FontWeight.Normal),
                color = colors.content,
                textAlign = TextAlign.Center,
            )
            when {
                key.subIcon != null -> {
                    SfIcon(
                        key.subIcon,
                        contentDescription = null,
                        size = 10.dp,
                        tint = colors.secondaryContent.copy(alpha = 0.75f),
                    )
                }
                key.letters.isNotEmpty() -> {
                    Text(
                        text = key.letters,
                        style = IosTypography.caption2.copy(fontSize = 9.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Medium),
                        color = colors.secondaryContent.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
                key.sub.isNotEmpty() -> {
                    Text(
                        text = key.sub,
                        style = IosTypography.caption2.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                        color = colors.secondaryContent.copy(alpha = 0.75f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private fun playDtmf(digit: String) {
    val tone = when (digit) {
        "1" -> android.media.ToneGenerator.TONE_DTMF_1
        "2" -> android.media.ToneGenerator.TONE_DTMF_2
        "3" -> android.media.ToneGenerator.TONE_DTMF_3
        "4" -> android.media.ToneGenerator.TONE_DTMF_4
        "5" -> android.media.ToneGenerator.TONE_DTMF_5
        "6" -> android.media.ToneGenerator.TONE_DTMF_6
        "7" -> android.media.ToneGenerator.TONE_DTMF_7
        "8" -> android.media.ToneGenerator.TONE_DTMF_8
        "9" -> android.media.ToneGenerator.TONE_DTMF_9
        "0" -> android.media.ToneGenerator.TONE_DTMF_0
        "*" -> android.media.ToneGenerator.TONE_DTMF_S
        "#" -> android.media.ToneGenerator.TONE_DTMF_P
        else -> return
    }
    runCatching {
        val generator = android.media.ToneGenerator(AudioManager.STREAM_DTMF, 60)
        generator.startTone(tone, 120)
    }
}

fun placeCall(context: Context, number: String, account: android.telecom.PhoneAccountHandle? = null) {
    val clean = number.trim()
    if (clean.isBlank()) return
    com.hk.dial.ui.calls.LastDialed.number = clean
    val uri = Uri.parse("tel:${Uri.encode(clean)}")
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager
    val placed = runCatching {
        if (telecom != null) {
            val extras = android.os.Bundle().apply {
                if (account != null) putParcelable(android.telecom.TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            }
            telecom.placeCall(uri, extras)
            true
        } else false
    }.getOrDefault(false)
    if (!placed) {
        val intent = Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply {
            if (account != null) putExtra(android.telecom.TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        }
        val started = runCatching { context.startActivity(intent) }.isSuccess
        if (!started) {
            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}
