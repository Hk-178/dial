@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
package com.hk.dial.ui.keypad

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.calls.LastDialed
import com.hk.dial.ui.components.ContactAvatar
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import java.util.Locale

private data class KeyDef(val digit: String, val letters: String = "")

private val keypadRows = listOf(
    listOf(KeyDef("1"), KeyDef("2", "ABC"), KeyDef("3", "DEF")),
    listOf(KeyDef("4", "GHI"), KeyDef("5", "JKL"), KeyDef("6", "MNO")),
    listOf(KeyDef("7", "PQRS"), KeyDef("8", "TUV"), KeyDef("9", "WXYZ")),
    listOf(KeyDef("*"), KeyDef("0", "+"), KeyDef("#")),
)

private val KeySize = 76.dp
private val KeyGapH = 22.dp
private val KeyGapV = 14.dp

@Composable
fun KeypadScreen(
    onOpenContactsSearch: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val viewModel = remember { KeypadViewModel(context) }
    LaunchedEffect(Unit) { viewModel.start() }
    val state = viewModel.state
    var pendingNumber by remember { mutableStateOf<String?>(null) }

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp)
                .padding(bottom = DockClearance),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                AnimatedVisibility(
                    visible = state.number.isNotEmpty(),
                    enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.8f),
                    exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.8f),
                ) {
                    GlassSurface(
                        modifier = Modifier.size(44.dp),
                        shape = CircleShape,
                        emphasis = GlassEmphasis.Regular,
                        onClick = { openNewContact(context, state.number) },
                    ) {
                        SfIcon("person.badge.plus", contentDescription = "Add to contacts", size = 20.dp, tint = LocalGlassColors.current.content)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            val display = formatDialNumber(state.number)
            val fontSize = when {
                display.length <= 10 -> 38.sp
                display.length <= 14 -> 32.sp
                display.length <= 18 -> 26.sp
                else -> 22.sp
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                        onLongClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                            val digits = clip.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
                            if (digits.isNotEmpty()) viewModel.setNumber(state.number + digits)
                        },
                    )
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = display.ifEmpty { " " },
                    style = IosTypography.largeTitle.copy(fontSize = fontSize, fontWeight = FontWeight.Normal),
                    color = LocalGlassColors.current.content,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }

            // Reserved space so keypad keys never move while typing (Amendment D).
            Box(modifier = Modifier.fillMaxWidth().height(150.dp)) {
                SuggestionCard(
                    number = state.number,
                    matches = state.matches,
                    onPick = { viewModel.setNumber(it.number) },
                    onMore = { onOpenContactsSearch(state.number) },
                    onAdd = { openNewContact(context, state.number) },
                )
            }

            Spacer(Modifier.height(12.dp))

            keypadRows.forEachIndexed { index, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(KeyGapH), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { key ->
                        KeyCircle(
                            digit = key.digit,
                            letters = key.letters,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.appendDigit(key.digit)
                            },
                            onLongClick = when (key.digit) {
                                "0" -> ({ haptic.performHapticFeedback(HapticFeedbackType.LongPress); viewModel.appendDigit("+") })
                                else -> null
                            },
                        )
                    }
                }
                if (index != keypadRows.lastIndex) Spacer(Modifier.height(KeyGapV))
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.width(KeySize * 3 + KeyGapH * 2),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(KeySize), contentAlignment = Alignment.Center) { /* empty */ }

                Spacer(Modifier.width(KeyGapH))

                Box(Modifier.size(KeySize), contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(KeySize)
                            .clip(CircleShape)
                            .background(DialGreen)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val target = state.number.ifBlank { LastDialed.number }
                                if (target.isBlank()) return@clickable
                                if (state.number.isBlank()) viewModel.setNumber(target)
                                val accounts = availableCallAccounts(context)
                                if (accounts.size > 1) pendingNumber = target else placeCall(context, target, accounts.firstOrNull())
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon(
                            if (wifiCallingAvailable(context)) "phone.badge.waveform.fill" else "phone.fill",
                            contentDescription = "Call",
                            size = 30.dp,
                            tint = Color.White,
                        )
                    }
                }

                Spacer(Modifier.width(KeyGapH))

                Box(Modifier.size(KeySize), contentAlignment = Alignment.Center) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.number.isNotEmpty(),
                        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.8f),
                        exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.8f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        viewModel.backspace()
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            SfIcon(
                                "delete.left",
                                contentDescription = "Backspace",
                                size = 28.dp,
                                tint = LocalGlassColors.current.content,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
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

@Composable
private fun KeyCircle(
    digit: String,
    letters: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    val colors = LocalGlassColors.current
    GlassSurface(
        modifier = Modifier.size(KeySize),
        shape = CircleShape,
        emphasis = GlassEmphasis.Regular,
        onClick = onClick,
        onLongClick = onLongClick,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = digit,
                style = IosTypography.title1.copy(fontSize = 34.sp, fontWeight = FontWeight.Normal),
                color = colors.content,
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    style = IosTypography.caption2.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp),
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

@Composable
private fun SuggestionCard(
    number: String,
    matches: List<T9Match>,
    onPick: (T9Match) -> Unit,
    onMore: () -> Unit,
    onAdd: () -> Unit,
) {
    val colors = LocalGlassColors.current
    AnimatedVisibility(
        visible = number.isNotEmpty(),
        enter = fadeIn(tween(180)) + slideInVertically(animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.82f, stiffness = 420f), initialOffsetY = { -24 }) + scaleIn(initialScale = 0.96f),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.98f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF1C1C1E))
                .animateContentSize(androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 380f))
                .padding(vertical = 6.dp),
        ) {
            val top = matches.firstOrNull()
            AnimatedContent(targetState = top?.contact?.id to top?.number, label = "suggestionTop") { _ ->
                if (top != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPick(top) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ContactAvatar(name = top.contact.name, number = top.number, photoUri = top.contact.photoUri, size = 36.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(top.contact.name, style = IosTypography.body, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(top.number, style = IosTypography.footnote, color = colors.secondaryContent, maxLines = 1)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onAdd)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            SfIcon("person.badge.plus", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text("Add to contacts", style = IosTypography.body, color = colors.content)
                    }
                }
            }
            if (top != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onMore)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                        SfIcon("magnifyingglass", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("${matches.size} More Results", style = IosTypography.body, color = colors.content)
                }
            }
        }
    }
}

private fun formatDialNumber(raw: String): String {
    val country = Locale.getDefault().country.ifBlank { "US" }
    val formatted = runCatching { android.telephony.PhoneNumberUtils.formatNumber(raw, country) }.getOrNull()
    return formatted?.takeIf { it.isNotBlank() } ?: raw
}

private fun openNewContact(context: Context, number: String) {
    val intent = android.content.Intent(android.content.Intent.ACTION_INSERT)
        .setType("vnd.android.cursor.dir/contact")
        .putExtra("phone", number)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
