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

@Composable
internal fun OnHoldBar(
    call: TelecomCall,
    nowMillis: Long,
    modifier: Modifier = Modifier,
    onSwap: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val title = call.name?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Ongoing call" }
    val seconds = call.connectedAt?.let { ((nowMillis - it) / 1000).toInt().coerceAtLeast(0) }
    Row(
        modifier
            .padding(horizontal = 24.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.container.copy(alpha = 0.35f))
            .clickable(onClick = onSwap)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon("pause.fill", contentDescription = null, size = 14.dp, tint = colors.secondaryContent)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            DialText(
                title,
                style = IosTypography.footnote,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DialText(
                text = buildString {
                    append(when (call.state) {
                        Call.STATE_HOLDING -> "On hold"
                        Call.STATE_RINGING -> "Incoming"
                        else -> "Ongoing"
                    })
                    if (seconds != null) append(" · ${formatElapsed(seconds)}")
                },
                style = IosTypography.caption2,
                color = colors.secondaryContent,
            )
        }
        DialText("Swap", style = IosTypography.caption1, color = DialGreen)
    }
}

/** Two-column participant grid that smoothly expands/collapses beneath the title. */
@Composable
internal fun ConferenceParticipants(
    participants: List<TelecomCall>,
    expanded: Boolean,
    nowMillis: Long,
) {
    val mode = PerfMode.effective
    val duration = when {
        mode.minimalAnimations -> 0
        mode.shortTransitions -> 140
        else -> 300
    }
    AnimatedVisibility(
        visible = expanded,
        enter = if (mode.minimalAnimations) EnterTransition.None else expandVertically(tween(duration)) + fadeIn(tween(duration)),
        exit = if (mode.minimalAnimations) ExitTransition.None else shrinkVertically(tween(duration)) + fadeOut(tween(duration)),
    ) {
        Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            participants.chunked(2).forEach { rowParticipants ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    rowParticipants.forEach { participant ->
                        ConferenceParticipant(participant, nowMillis, Modifier.weight(1f))
                    }
                    if (rowParticipants.size == 1) Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
internal fun ConferenceParticipant(
    participant: TelecomCall,
    nowMillis: Long,
    modifier: Modifier = Modifier,
) {
    val colors = LocalGlassColors.current
    val title = participant.name?.takeIf { it.isNotBlank() }
        ?: participant.number.ifBlank { "Unknown" }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(colors.container.copy(alpha = 0.25f))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(56.dp).clip(CircleShape).background(colors.container),
            contentAlignment = Alignment.Center,
        ) {
            DialText(
                avatarLetter(title, participant.number),
                style = IosTypography.title2,
                color = colors.secondaryContent,
            )
        }
        Spacer(Modifier.height(8.dp))
        DialText(
            title,
            style = IosTypography.body,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (participant.number.isNotBlank()) {
            DialText(
                participant.number,
                style = IosTypography.caption2,
                color = colors.secondaryContent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        participant.connectedAt?.let { connectedAt ->
            DialText(
                formatElapsed(((nowMillis - connectedAt) / 1000).toInt().coerceAtLeast(0)),
                style = IosTypography.caption2,
                color = colors.secondaryContent,
            )
        }
        val canDrop = CallRegistry.canDropFromConference(participant)
        val canSeparate = CallRegistry.canSeparateFromConference(participant)
        if (canDrop || canSeparate) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canDrop) {
                    ConferenceAction("Drop", destructive = true) {
                        CallRegistry.dropFromConference(participant)
                    }
                }
                if (canSeparate) {
                    ConferenceAction("Private") {
                        CallRegistry.separateFromConference(participant)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ConferenceAction(label: String, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(colors.container.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    ) {
        DialText(
            label,
            style = IosTypography.caption1,
            color = if (destructive) colors.destructive else DialGreen,
        )
    }
}

/** Places children centred horizontally, each one's centre at a fraction of the height. */
