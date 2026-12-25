package com.hk.dial.ui.call

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.hk.dial.data.recordings.CallRecordingStore
import com.hk.dial.data.contacts.CallWallpaperStore
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.data.directory.identityFor
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.scale.PerfMode
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.DialTonePlayer
import com.hk.dial.ui.components.rememberContactPhoto
import com.hk.dial.ui.keypad.availableCallAccounts
import com.hk.dial.ui.keypad.placeCall
import com.hk.dial.util.avatarLetter
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.random.Random

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */

@Composable
internal fun PercentLayout(
    fractions: List<Float>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val childConstraints = Constraints(
            minWidth = 0,
            maxWidth = constraints.maxWidth,
            minHeight = 0,
            maxHeight = constraints.maxHeight,
        )
        val placeables = measurables.map { it.measure(childConstraints) }
        val height = if (constraints.maxHeight == Constraints.Infinity) 0 else constraints.maxHeight
        layout(constraints.maxWidth, height) {
            placeables.forEachIndexed { index, placeable ->
                val fraction = fractions.getOrElse(index) { 0f }
                val x = (constraints.maxWidth - placeable.width) / 2
                val y = (height * fraction - placeable.height / 2f).roundToInt()
                placeable.place(x, y)
            }
        }
    }
}

/**
 * One persistent call layout for incoming, dialing, ongoing and conference
 * calls. Button slots never move: the answer morph moves and stretches the
 * declining glass pill into the exact End pill, while the conference morph
 * converges the header and on-hold bar into one title with stationary buttons.
 */
@Composable
internal fun CallLayout(
    name: String,
    number: String,
    status: String,
    isWifi: Boolean,
    hasLargeImage: Boolean,
    headerLabel: String,
    showIncomingHeader: Boolean,
    answerProgress: Float,
    incomingSlide: Float,
    conference: Boolean,
    conferenceProgress: Float,
    participants: List<TelecomCall>,
    fallbackParticipants: List<TelecomCall>,
    conferenceExpanded: Boolean,
    onToggleConference: () -> Unit,
    nowMillis: Long,
    ending: Boolean,
    backgroundCall: TelecomCall?,
    onSwapBackground: (TelecomCall) -> Unit,
    muted: Boolean,
    recording: Boolean,
    recordEnabled: Boolean,
    speakerActive: Boolean,
    showButtons: Boolean,
    showControls: Boolean,
    onMute: () -> Unit,
    onRecord: () -> Unit,
    moreExpanded: Boolean,
    onMoreExpandedChange: (Boolean) -> Unit,
    moreItems: List<CallMenuAction>,
    speakerMenuExpanded: Boolean,
    onSpeakerMenuExpandedChange: (Boolean) -> Unit,
    audioItems: List<CallMenuAction>,
    bluetoothAvailable: Boolean,
    onToggleSpeaker: () -> Unit,
    onDialPad: () -> Unit,
    onEndOrDecline: () -> Unit,
    onAnswer: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val a = answerProgress.coerceIn(0f, 1f)
    val c = conferenceProgress.coerceIn(0f, 1f)
    val invertedA = 1f - a
    val invertedC = 1f - c
    val spread = 74.dp
    val morphAlpha = a * invertedC
    val slide = incomingSlide.coerceIn(0f, 1f)
    val visibleParticipants = participants.ifEmpty { fallbackParticipants }

    PercentLayout(
        fractions = listOf(0.16f, 0.21f, 0.27f, 0.42f, 0.67f, 0.81f),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Slot 0: incoming header and ongoing / conference title crossfade.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (showIncomingHeader && invertedA > 0.001f) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(top = 18.dp, start = 24.dp, end = 24.dp)
                        .alpha(invertedA * slide)
                        .graphicsLayer { translationY = (36.dp * -a + 60.dp * (1f - slide)).toPx() },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DialText(
                        text = headerLabel,
                        style = IosTypography.title3,
                        color = colors.content,
                        fontWeight = FontWeight.Medium,
                    )
                    if (!hasLargeImage) {
                        Spacer(Modifier.height(20.dp))
                        Box(
                            Modifier.size(96.dp).clip(CircleShape).background(colors.container),
                            contentAlignment = Alignment.Center,
                        ) {
                            DialText(
                                text = avatarLetter(name, number),
                                style = IosTypography.largeTitle,
                                color = colors.secondaryContent,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    DialText(
                        text = name.ifBlank { "Unknown" },
                        style = IosTypography.largeTitle,
                        color = colors.content,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (number.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        DialText(text = number, style = IosTypography.subheadline, color = colors.secondaryContent)
                    }
                }
            }
            if (a > 0.001f) {
                Box(
                    Modifier
                        .alpha(a)
                        .graphicsLayer { translationY = invertedA * 36.dp.toPx() },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.graphicsLayer {
                            alpha = invertedC
                            translationY = c * 28.dp.toPx()
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        ShrinkToFitName(name, Modifier.fillMaxWidth().padding(horizontal = 28.dp))
                    }
                    if (c > 0.001f) {
                        Box(
                            Modifier
                                .alpha(c)
                                .graphicsLayer { translationY = -invertedC * 28.dp.toPx() },
                            contentAlignment = Alignment.Center,
                        ) {
                            ConferenceTitle(
                                expanded = conferenceExpanded,
                                enabled = c > 0.5f && conference,
                                onToggle = onToggleConference,
                            )
                        }
                    }
                }
            }
        }

        // Slots 1 & 2: caller number and timer; the current header travels down
        // toward the centre as the conference title forms above.
        Box(
            Modifier
                .fillMaxWidth()
                .alpha(morphAlpha)
                .graphicsLayer { translationY = c * 34.dp.toPx() },
            contentAlignment = Alignment.Center,
        ) {
            DialText(
                text = number.ifBlank { "Unknown number" },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                style = IosTypography.body,
                fontSize = 18.sp,
                color = colors.secondaryContent,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
                Modifier
                    .alpha(morphAlpha)
                    .graphicsLayer { translationY = c * 34.dp.toPx() },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isWifi) {
                    VowifiBadge()
                    Spacer(Modifier.width(8.dp))
                }
                DialText(
                    text = status,
                    style = IosTypography.title3,
                    fontSize = 22.sp,
                    color = colors.content,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (a * c > 0.001f) {
                DialText(
                    text = status,
                    modifier = Modifier
                        .alpha(a * c)
                        .graphicsLayer { translationY = -invertedC * 34.dp.toPx() },
                    style = IosTypography.title3,
                    fontSize = 22.sp,
                    color = colors.content,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Slot 3: on-hold bar rises to meet the header on merge; conference
        // participants expand into two columns below the title.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (backgroundCall != null && morphAlpha > 0.001f) {
                OnHoldBar(
                    call = backgroundCall,
                    nowMillis = nowMillis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp)
                        .alpha(morphAlpha)
                        .graphicsLayer { translationY = -c * 84.dp.toPx() },
                    onSwap = { onSwapBackground(backgroundCall) },
                )
            }
            if (visibleParticipants.isNotEmpty() && c > 0.001f) {
                Box(
                    Modifier
                        .alpha(c)
                        .graphicsLayer { translationY = invertedC * 18.dp.toPx() },
                ) {
                    ConferenceParticipants(
                        participants = visibleParticipants,
                        expanded = conferenceExpanded && c > 0.5f,
                        nowMillis = nowMillis,
                    )
                }
            }
        }

        // Slot 4: secondary controls. Visible during incoming ring too so the
        // user can mute / use more before attending; they never move.
        Box(
            Modifier
                .fillMaxWidth()
                .alpha(if (showButtons && showControls) 1f else 0f),
        ) {
            if (showButtons && showControls) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 30.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    OngoingCallButton("mic.slash.fill", "Mute", active = muted, enabled = showControls, onClick = onMute)
                    OngoingCallButton(
                        "record.circle",
                        "Record",
                        active = recording,
                        enabled = recordEnabled,
                        onClick = onRecord,
                    )
                    CallMenu(
                        expanded = moreExpanded,
                        onExpandedChange = onMoreExpandedChange,
                        items = moreItems,
                        enabled = showControls,
                        symbol = "ellipsis",
                        label = "More",
                    )
                }
            } else {
                Spacer(Modifier)
            }
        }

        // Slot 5: end/answer morph is always visible. Speaker/dial-pad stay
        // answer-only to avoid overlapping the incoming answer/decline buttons.
        Box(Modifier.fillMaxWidth().height(70.dp)) {
            if (showButtons && showControls) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 30.dp)
                        .alpha(a),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    if (bluetoothAvailable && audioItems.isNotEmpty()) {
                        CallMenu(
                            expanded = speakerMenuExpanded,
                            onExpandedChange = onSpeakerMenuExpandedChange,
                            items = audioItems,
                            enabled = a > 0.5f,
                            active = speakerActive,
                            symbol = "speaker.wave.2.fill",
                            label = "Speaker",
                        )
                    } else {
                        OngoingCallButton(
                            "speaker.wave.2.fill",
                            "Speaker",
                            active = speakerActive,
                            enabled = a > 0.5f,
                            onClick = onToggleSpeaker,
                        )
                    }
                    Spacer(Modifier.size(128.dp, 63.dp))
                    OngoingCallButton(
                        "circle.grid.3x3.fill",
                        "Dial pad",
                        enabled = a > 0.5f,
                        onClick = onDialPad,
                    )
                }
            }
            if (invertedA > 0.001f) {
                AnswerButton(
                    progress = a,
                    spread = spread,
                    modifier = Modifier.align(Alignment.Center),
                    enabled = !ending,
                    onClick = onAnswer,
                )
            }
            EndCallPill(
                // Layout offset, not a draw translation: the pill's tap area is
                // exactly where it is drawn in every animation frame.
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset { IntOffset(-(spread * invertedA).roundToPx(), 0) },
                width = lerp(76.dp, 128.dp, a),
                height = lerp(76.dp, 63.dp, a),
                iconSize = lerp(32.dp, 28.dp, a),
                onClick = onEndOrDecline,
            )
        }
    }
}

/** One row of a call-screen menu. [checked] non-null shows the selection checkmark. */
