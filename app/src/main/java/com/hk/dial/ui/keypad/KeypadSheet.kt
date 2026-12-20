package com.hk.dial.ui.keypad

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.ContactAvatar
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.render.Backdrop
import io.github.neoruaa.glasmio.glass.LocalGlassBackdrop
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class KeyDef(val digit: String, val letters: String = "", val sub: String = "")

private val keypadRows = listOf(
    listOf(KeyDef("1", sub = "voicemail"), KeyDef("2", "ABC"), KeyDef("3", "DEF")),
    listOf(KeyDef("4", "GHI"), KeyDef("5", "JKL"), KeyDef("6", "MNO")),
    listOf(KeyDef("7", "PQRS"), KeyDef("8", "TUV"), KeyDef("9", "WXYZ")),
    listOf(KeyDef("*"), KeyDef("0", sub = "+"), KeyDef("#")),
)

@Composable
fun KeypadSheet(
    state: KeypadUiState,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onPickMatch: (T9Match) -> Unit,
    onCall: (String) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop = LocalGlassBackdrop.current,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val offsetY = remember { Animatable(520f) }
    val dismissDistance = with(density) { 260.dp.toPx() }

    LaunchedEffect(Unit) {
        offsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 420f))
    }

    fun dismiss() {
        scope.launch {
            offsetY.animateTo(dismissDistance, spring(dampingRatio = 0.92f, stiffness = 520f))
            onDismiss()
        }
    }

    GlassSurface(
        modifier = modifier
            .offset { IntOffset(0, offsetY.value.roundToInt()) }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (offsetY.value > dismissDistance * 0.35f) {
                                dismiss()
                            } else {
                                offsetY.animateTo(0f, spring(dampingRatio = 0.86f, stiffness = 500f))
                            }
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        scope.launch {
                            offsetY.snapTo((offsetY.value + dragAmount).coerceAtLeast(0f))
                        }
                    },
                )
            }
            .fillMaxWidth(),
        backdrop = backdrop,
        shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp),
        emphasis = GlassEmphasis.Regular,
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .padding(top = 8.dp, bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .width(40.dp)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color.White.copy(alpha = 0.22f))
        )

        if (state.number.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = state.number,
                style = IosTypography.largeTitle.copy(fontSize = 34.sp, fontWeight = FontWeight.Light),
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Clip,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            )
            if (state.matches.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.matches, key = { it.contact.id.toString() + "|" + it.number }) { match ->
                        MatchChip(match = match, onClick = { onPickMatch(match) })
                    }
                }
            }
        } else {
            Spacer(Modifier.height(10.dp))
        }

        Spacer(Modifier.height(10.dp))
        keypadRows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                row.forEach { key ->
                    KeyButton(
                        key = key,
                        onClick = {
                            playDtmf(context, key.digit)
                            onDigit(if (key.digit == "0" && state.number.isNotEmpty()) "0" else key.digit)
                        },
                        onLongClick = when (key.digit) {
                            "0" -> ({ if (state.number.isEmpty()) onDigit("+") else onDigit("0") })
                            "1" -> null
                            else -> null
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                GlasmioIconButton(onClick = { dismiss() }, size = 44.dp) {
                    SfIcon("circle.grid.3x3.fill", contentDescription = "Hide keypad", size = 20.dp, tint = colors.content)
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                GlassSurface(
                    modifier = Modifier
                        .width(132.dp)
                        .height(54.dp),
                    shape = RoundedCornerShape(27.dp),
                    emphasis = GlassEmphasis.Prominent,
                    navigationSurfaceColor = DialGreen,
                    onClick = { onCall(state.number) },
                ) {
                    SfIcon("phone.fill", contentDescription = "Call", size = 24.dp, tint = Color.White)
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                if (state.number.isNotEmpty()) {
                    GlasmioIconButton(
                        onClick = onBackspace,
                        onLongClick = onClear,
                        size = 44.dp,
                    ) {
                        SfIcon("delete.left", contentDescription = "Backspace", size = 22.dp, tint = colors.content)
                    }
                } else {
                    Spacer(Modifier.size(44.dp))
                }
            }
        }
    }
    }
}

@Composable
private fun MatchChip(match: T9Match, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ContactAvatar(name = match.contact.name, number = match.number, photoUri = match.contact.photoUri, size = 28.dp)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(match.contact.name, style = IosTypography.footnote, color = colors.content, maxLines = 1)
            Text(match.number, style = IosTypography.caption2, color = colors.secondaryContent, maxLines = 1)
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
        modifier = modifier.height(56.dp),
        shape = RoundedCornerShape(18.dp),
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
                style = IosTypography.title1.copy(fontWeight = FontWeight.Light, fontSize = 30.sp),
                color = colors.content,
            )
            val sub = when {
                key.letters.isNotEmpty() -> key.letters
                key.sub == "+" -> "+"
                else -> ""
            }
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    style = IosTypography.caption2.copy(letterSpacing = 1.sp),
                    color = colors.secondaryContent,
                )
            }
        }
    }
}

private fun playDtmf(context: Context, digit: String) {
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
        // generator.release() would cut tone; let it be GC'd after short use.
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
