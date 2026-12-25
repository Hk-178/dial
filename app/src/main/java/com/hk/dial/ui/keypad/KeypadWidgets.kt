package com.hk.dial.ui.keypad

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.hk.dial.ui.components.DialText as Text
import com.hk.dial.ui.scale.LocalUiScale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.hk.dial.ui.components.ContactAvatar
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import kotlinx.coroutines.delay

@Composable
internal fun GlassCircleButton(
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
internal fun PopoverIconAction(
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
internal fun NumberDisplay(
    number: String,
    selected: Boolean,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
) {
    val uiScale = LocalUiScale.current
    val context = LocalContext.current
    val country = remember(context) { com.hk.dial.util.phoneCountryIso(context) }
    val display = remember(number, country) { com.hk.dial.util.formatPhoneNumber(number, country) }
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
internal fun KeyCircle(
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
internal fun BackspaceButton(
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
internal fun SuggestionCard(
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

internal fun readClipboardDigits(context: Context): String = runCatching {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return@runCatching ""
    val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
    text.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
}.getOrDefault("")

internal fun copyNumber(context: Context, number: String) {
    if (number.isEmpty()) return
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText("Phone number", number))
}

internal fun openNewContact(context: Context, number: String) {
    com.hk.dial.util.openAddContact(context, number)
}

internal data class KeyDef(val digit: String, val letters: String = "")

internal val keypadRows = listOf(
    listOf(KeyDef("1"), KeyDef("2", "ABC"), KeyDef("3", "DEF")),
    listOf(KeyDef("4", "GHI"), KeyDef("5", "JKL"), KeyDef("6", "MNO")),
    listOf(KeyDef("7", "PQRS"), KeyDef("8", "TUV"), KeyDef("9", "WXYZ")),
    listOf(KeyDef("*"), KeyDef("0", "+"), KeyDef("#")),
)
