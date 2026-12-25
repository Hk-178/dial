package com.hk.dial.ui.call

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */

@Composable
internal fun DtmfPad(
    entered: String,
    addCallMode: Boolean,
    onDigitPress: (Char) -> Unit,
    onDigitRelease: () -> Unit,
    onBackspace: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPaste: () -> Unit,
    onCall: () -> Unit,
    onOpenContacts: () -> Unit,
    onEndCall: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.25f to Color.Black.copy(alpha = 0.8f), 1f to Color.Black))
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClose) {
                SfIcon("xmark", contentDescription = "Close keypad", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.weight(1f))
            DialText(if (addCallMode) "Add call" else "Keypad", style = IosTypography.headline, color = colors.content)
            Spacer(Modifier.weight(1f))
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onOpenContacts) {
                SfIcon("person.crop.circle", contentDescription = "Choose contact", size = 20.dp, tint = colors.content)
            }
        }
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .background(colors.container.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = entered,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                textStyle = IosTypography.title2.copy(color = colors.content, textAlign = TextAlign.Center),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(DialGreen),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        ) {
            listOf(
                Triple("doc.on.doc", "Copy", onCopy),
                Triple("scissors", "Cut", onCut),
                Triple("doc.on.clipboard", "Paste", onPaste),
            ).forEach { (symbol, label, action) ->
                GlassSurface(
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    emphasis = GlassEmphasis.Regular,
                    onClick = action,
                ) {
                    SfIcon(symbol, contentDescription = label, size = 20.dp, tint = colors.content)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { digit ->
                    DtmfKey(
                        digit = digit,
                        onPress = { onDigitPress(digit[0]) },
                        onRelease = onDigitRelease,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (addCallMode) {
                Box(Modifier.align(Alignment.CenterStart)) {
                    GlassSurface(
                        modifier = Modifier.size(64.dp),
                        shape = CircleShape,
                        emphasis = GlassEmphasis.Prominent,
                        onClick = onCall,
                    ) {
                        SfIcon("phone.fill", contentDescription = "Call", size = 28.dp, tint = Color.White)
                    }
                }
            } else {
                Spacer(Modifier.size(54.dp))
            }
            EndCallPill(
                width = 76.dp,
                height = 76.dp,
                iconSize = 32.dp,
                label = "End call",
                onClick = onEndCall,
            )
            Box(Modifier.align(Alignment.CenterEnd)) {
                GlassSurface(modifier = Modifier.size(54.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onBackspace) {
                    SfIcon("delete.left", contentDescription = "Backspace", size = 24.dp, tint = colors.content)
                }
            }
        }
    }
}

@Composable
internal fun AddCallContactPicker(onClose: () -> Unit, onPick: (String) -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    var query by remember { mutableStateOf("") }
    val directory by NumberDirectory.get(context).snapshot.collectAsState()
    val contacts = directory.contacts
    val filtered = contacts.filter { c ->
        query.isBlank() || c.name.contains(query, true) || c.numbers.any { it.contains(query, true) }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding()) {
        // Generous top padding keeps the page header clear of the status bar and
        // the call controls it replaces.
        Spacer(Modifier.height(40.dp))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClose) {
                SfIcon("xmark", contentDescription = "Cancel add call", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(10.dp))
            DialText("Add call", style = IosTypography.headline, color = colors.content)
        }
        Spacer(Modifier.height(20.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.container.copy(alpha = 0.32f))
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SfIcon("magnifyingglass", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = IosTypography.body.copy(color = colors.content),
                cursorBrush = SolidColor(DialGreen),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isBlank()) DialText("Search contacts", style = IosTypography.body, color = colors.tertiaryContent)
                    inner()
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f)) {
            items(filtered, key = { it.id }) { contact ->
                contact.numbers.forEach { number ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { onPick(number) }
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(colors.container),
                            contentAlignment = Alignment.Center,
                        ) {
                            DialText(avatarLetter(contact.name, number), style = IosTypography.body, color = colors.secondaryContent)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            DialText(contact.name, style = IosTypography.body, color = colors.content)
                            DialText(number, style = IosTypography.footnote, color = colors.secondaryContent)
                        }
                    }
                }
            }
        }
    }
}

/** Translucent red/green tint so Glasmio's own glass press effect stays visible. */
@Composable
internal fun AnswerButton(
    progress: Float,
    spread: Dp,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val alpha = (1f - progress).coerceIn(0f, 1f)
    if (alpha > 0.001f) {
        GlassSurface(
            modifier = modifier
                .offset { IntOffset((spread * (1f - progress)).roundToPx(), 0) }
                .size(76.dp)
                .graphicsLayer {
                    val s = 1f - 0.35f * progress
                    scaleX = s
                    scaleY = s
                    this.alpha = alpha
                },
            shape = CircleShape,
            emphasis = GlassEmphasis.Prominent,
            navigationSurfaceColor = DialGreen,
            navigationSurfaceAlphaMultiplier = CallGlassTint,
            enabled = enabled && progress < 0.4f,
            onClick = onClick,
        ) {
            SfIcon("phone.fill", contentDescription = "Answer", size = 32.dp, tint = Color.White)
        }
    }
}

/** The one persistent decline / end composable: red-tinted Glasmio glass pill. */
@Composable
internal fun EndCallPill(
    modifier: Modifier = Modifier,
    width: Dp = 128.dp,
    height: Dp = 63.dp,
    iconSize: Dp = 28.dp,
    label: String = "End call",
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    GlassSurface(
        modifier = modifier.size(width, height),
        shape = RoundedCornerShape(999.dp),
        emphasis = GlassEmphasis.Prominent,
        navigationSurfaceColor = colors.destructive,
        navigationSurfaceAlphaMultiplier = CallGlassTint,
        onClick = onClick,
    ) {
        SfIcon("phone.down.fill", contentDescription = label, size = iconSize, tint = Color.White)
    }
}

@Composable
internal fun SimPicker(
    accounts: List<PhoneAccountHandle>,
    onSelect: (PhoneAccountHandle) -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val telecom = remember { context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager }
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            shape = RoundedCornerShape(22.dp),
            emphasis = GlassEmphasis.Regular,
        ) {
            Column(Modifier.padding(18.dp)) {
                DialText("Choose a SIM", style = IosTypography.headline, color = colors.content)
                Spacer(Modifier.height(8.dp))
                if (accounts.isEmpty()) {
                    DialText(
                        "No call-capable SIM found.",
                        style = IosTypography.subheadline,
                        color = colors.secondaryContent,
                    )
                }
                accounts.forEach { handle ->
                    val label = runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }
                        .getOrNull()?.takeIf { it.isNotBlank() } ?: handle.id
                    Row(
                        Modifier.fillMaxWidth().clickable { onSelect(handle) }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SfIcon("simcard", contentDescription = null, size = 20.dp, tint = colors.content)
                        Spacer(Modifier.width(12.dp))
                        DialText(label, style = IosTypography.body, color = colors.content)
                    }
                }
                Spacer(Modifier.height(6.dp))
                DialText(
                    "Cancel",
                    style = IosTypography.body,
                    color = colors.secondaryContent,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onCancel).padding(vertical = 8.dp),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
internal fun DtmfKey(digit: String, onPress: () -> Unit, onRelease: () -> Unit) {
    val colors = LocalGlassColors.current
    GlassSurface(
        modifier = Modifier
            .size(54.dp)
            .pointerInput(digit) {
                detectTapGestures(
                    onPress = {
                        onPress()
                        tryAwaitRelease()
                        onRelease()
                    },
                )
            },
        shape = CircleShape,
        emphasis = GlassEmphasis.Regular,
    ) {
        DialText(digit, style = IosTypography.title2, color = colors.content)
    }
}
