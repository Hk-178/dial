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

/** Builds the More menu actions for the current call and any background call. */
internal fun buildMoreMenuItems(
    call: TelecomCall,
    conference: Boolean,
    held: Boolean,
    backgroundCall: TelecomCall?,
    onAddCall: () -> Unit,
): List<CallMenuAction> = buildList {
    if (conference) {
        add(CallMenuAction("Add call", "person.badge.plus", onClick = onAddCall))
        if (backgroundCall != null) {
            if (call.call.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) {
                add(CallMenuAction("Swap", "arrow.left.arrow.right") { CallRegistry.swapConference(call) })
            }
            if (call.call.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true) {
                add(CallMenuAction("Merge", "arrow.triangle.merge") { CallRegistry.mergeConference(call) })
            }
        }
    } else if (backgroundCall != null) {
        val mergeable = CallRegistry.canMerge(call, backgroundCall)
        add(CallMenuAction("Merge", "arrow.triangle.merge", enabled = mergeable) {
            if (mergeable) CallRegistry.merge(call.call, backgroundCall.call)
        })
        add(CallMenuAction("Swap", "arrow.left.arrow.right") {
            if (backgroundCall.state == Call.STATE_RINGING) CallRegistry.answer(backgroundCall.call)
            else CallRegistry.toggleHold(backgroundCall.call)
        })
    } else {
        add(CallMenuAction("Add call", "person.badge.plus", onClick = onAddCall))
        add(
            CallMenuAction(
                label = if (held) "Resume" else "Hold",
                symbol = if (held) "play.fill" else "pause.fill",
            ) { CallRegistry.toggleHold(call.call) },
        )
    }
}

/** Builds the speaker/audio output menu actions. */
internal fun buildAudioMenuItems(): List<CallMenuAction> = buildList {
    val route = CallRegistry.audioRoute
    val mask = CallRegistry.supportedRoutes
    if ((mask and (CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_WIRED_HEADSET)) != 0) {
        add(
            CallMenuAction(
                label = "Wired or earpiece",
                symbol = "phone.fill",
                checked = route == CallAudioState.ROUTE_EARPIECE || route == CallAudioState.ROUTE_WIRED_HEADSET,
            ) { CallRegistry.requestAudioRoute(CallAudioState.ROUTE_WIRED_OR_EARPIECE) },
        )
    }
    if ((mask and CallAudioState.ROUTE_SPEAKER) != 0) {
        add(
            CallMenuAction("Speaker", "speaker.wave.2.fill", checked = route == CallAudioState.ROUTE_SPEAKER) {
                CallRegistry.requestAudioRoute(CallAudioState.ROUTE_SPEAKER)
            },
        )
    }
    if ((mask and CallAudioState.ROUTE_BLUETOOTH) != 0) {
        val devices = CallRegistry.bluetoothDevices
        if (devices.isEmpty()) {
            add(
                CallMenuAction("Bluetooth", "dot.radiowaves.left.and.right", checked = route == CallAudioState.ROUTE_BLUETOOTH) {
                    CallRegistry.requestAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
                },
            )
        } else {
            devices.forEach { device ->
                val label = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                add(
                    CallMenuAction(
                        label = label,
                        symbol = "dot.radiowaves.left.and.right",
                        checked = route == CallAudioState.ROUTE_BLUETOOTH &&
                            CallRegistry.activeBluetoothDevice == device,
                    ) { CallRegistry.requestBluetooth(device) },
                )
            }
        }
    }
}
