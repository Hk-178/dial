package com.hk.dial.ui.call

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.keypad.availableCallAccounts
import io.github.neoruaa.glasmio.ui.GlasmioButton
import com.hk.dial.theme.DialGreen
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import com.hk.dial.ui.scale.GpuMode

@Composable
internal fun BoxScope.CallScreenOverlays(
    context: Context,
    call: TelecomCall,
    clipboard: ClipboardManager,
    gpuMode: GpuMode,
    dtmf: CallDtmfState,
    recordingState: CallRecordingState,
    keypadOpen: Boolean,
    addCallOpen: Boolean,
    showContactPicker: Boolean,
    selectingAccount: Boolean,
    showRolePrompt: Boolean,
    onAddNumber: (String) -> Unit,
    onCloseKeypad: () -> Unit,
    onOpenContactPicker: () -> Unit,
    onContactPickerClose: () -> Unit,
    onDismissRolePrompt: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalGlassColors.current
        AnimatedVisibility(
            visible = keypadOpen,
            enter = when {
                gpuMode.minimalAnimations -> fadeIn(tween(0))
                gpuMode.shortTransitions -> slideInVertically(tween(140)) { it / 3 } + fadeIn(tween(120))
                else -> slideInVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn()
            },
            exit = when {
                gpuMode.minimalAnimations -> fadeOut(tween(0))
                gpuMode.shortTransitions -> slideOutVertically(tween(120)) { it / 3 } + fadeOut(tween(100))
                else -> slideOutVertically(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)) { it } + fadeOut()
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            DtmfPad(
                entered = dtmf.entered,
                addCallMode = addCallOpen,
                onDigitPress = dtmf::startDigitTone,
                onDigitRelease = dtmf::stopDigitTone,
                onBackspace = { dtmf.entered = dtmf.entered.dropLast(1) },
                onCopy = { if (dtmf.entered.isNotBlank()) clipboard.setText(AnnotatedString(dtmf.entered)) },
                onCut = {
                    if (dtmf.entered.isNotBlank()) {
                        clipboard.setText(AnnotatedString(dtmf.entered))
                        dtmf.entered = ""
                    }
                },
                onPaste = {
                    val pasted = clipboard.getText()?.text?.filter { it.isDigit() || it in "*#+" }.orEmpty()
                    if (pasted.isNotBlank()) dtmf.entered += pasted
                },
                onCall = { if (dtmf.entered.isNotBlank()) onAddNumber(dtmf.entered) else onCloseKeypad() },
                onOpenContacts = onOpenContactPicker,
                onEndCall = {
                    recordingState.stop()
                    CallRegistry.end(call.call)
                    onDismiss()
                },
                onClose = onCloseKeypad,
            )
        }

        AnimatedVisibility(
            visible = showContactPicker,
            enter = slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 380f)) { it } + fadeIn(),
            exit = slideOutHorizontally(spring(dampingRatio = 0.9f, stiffness = 360f)) { it } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            AddCallContactPicker(
                onClose = onContactPickerClose,
                onPick = onAddNumber,
            )
        }

        if (selectingAccount) {
            SimPicker(
                accounts = remember { availableCallAccounts(context) },
                onSelect = { account -> CallRegistry.selectPhoneAccount(call, account) },
                onCancel = {
                    CallRegistry.end(call.call)
                    onDismiss()
                },
            )
        }

        if (showRolePrompt) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable { onDismissRolePrompt() },
                contentAlignment = Alignment.Center,
            ) {
                GlassSurface(shape = RoundedCornerShape(20.dp), emphasis = GlassEmphasis.Regular) {
                    Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        DialText("Use Dial for calls", style = IosTypography.headline, color = colors.content)
                        Spacer(Modifier.height(8.dp))
                        DialText(
                            "Make Dial your default phone app so calls are handled here.",
                            style = IosTypography.subheadline,
                            color = colors.secondaryContent,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            GlasmioButton(onClick = onDismissRolePrompt) {
                                DialText("Not now", style = IosTypography.body, color = colors.content)
                            }
                            GlasmioButton(onClick = {
                                onDismissRolePrompt()
                                onRequestDefaultDialer()
                            }) {
                                DialText("Set default", style = IosTypography.body, color = DialGreen)
                            }
                        }
                    }
                }
            }
        }
}
