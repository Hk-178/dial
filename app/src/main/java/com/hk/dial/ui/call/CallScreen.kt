package com.hk.dial.ui.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.CallWallpaperStore
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import com.hk.dial.ui.components.rememberContactPhoto
import com.hk.dial.ui.keypad.placeCall
import com.hk.dial.util.avatarLetter
import com.hk.dial.util.normalizePhoneNumber
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.glass.createProgressiveBackdropBlurRenderEffect
import io.github.neoruaa.glasmio.icons.SfIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private val EndCallRed = Color(0xFFFF453A)
private val AnswerGreen = Color(0xFF34C759)

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */
@Composable
fun CallScreen(call: TelecomCall, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current

    val contact by produceState<Contact?>(null, call.number) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                ContactsRepository(context).loadAll().firstOrNull { c ->
                    c.numbers.any { normalizePhoneNumber(it) == normalizePhoneNumber(call.number) }
                }
            }.getOrNull()
        }
    }
    val contactId = contact?.id
    val displayName = contact?.name ?: call.name ?: call.number
    val photoUri = contact?.photoUri ?: call.photoUri

    val wallpaper by produceState<ImageBitmap?>(null, contactId) {
        val id = contactId ?: return@produceState
        value = withContext(Dispatchers.IO) {
            CallWallpaperStore.read(context, id)?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
        }
    }
    val photo = rememberContactPhoto(photoUri, targetPx = 900)
    val background = wallpaper ?: photo
    val hasLargeImage = background != null && background.width >= 512

    val ringing = call.incoming && call.state == Call.STATE_RINGING
    val held = call.state == Call.STATE_HOLDING
    val active = call.state == Call.STATE_ACTIVE
    var elapsed by remember { mutableIntStateOf(0) }
    LaunchedEffect(call.state) {
        if (call.state != Call.STATE_ACTIVE) return@LaunchedEffect
        val start = SystemClock.elapsedRealtime()
        while (true) {
            elapsed = ((SystemClock.elapsedRealtime() - start) / 1000).toInt()
            delay(500)
        }
    }

    val muted = CallRegistry.muted
    val speaker = CallRegistry.audioRoute == CallAudioState.ROUTE_SPEAKER
    var keypadOpen by remember { mutableStateOf(false) }
    var newCallMode by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var layerSize by remember { mutableStateOf(IntSize.Zero) }

    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull() }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { tone?.release() }
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
        }
    }

    fun pressDigit(digit: Char) {
        entered += digit
        if (newCallMode) {
            runCatching { tone?.startTone(dtmfTone(digit), 90) }
        } else {
            CallRegistry.playDtmf(call.call, digit)
        }
    }

    fun stopRecording() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
        recording = false
    }

    fun startRecording() {
        val file = File(context.filesDir, "recordings/call_${System.currentTimeMillis()}.m4a")
        val next = MediaRecorder(context)
        val started = runCatching {
            file.parentFile?.mkdirs()
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setOutputFile(file.absolutePath)
            next.prepare()
            next.start()
        }
        if (started.isSuccess) {
            recorder = next
            recording = true
        } else {
            runCatching { next.release() }
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
        }
    }

    val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording()
        else Toast.makeText(context, "Microphone permission is needed", Toast.LENGTH_SHORT).show()
    }

    BackHandler(enabled = true) { onDismiss() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (hasLargeImage) {
            Image(
                bitmap = background,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { layerSize = it }
                    .graphicsLayer {
                        if (layerSize.width > 0 && layerSize.height > 0) {
                            renderEffect = createProgressiveBackdropBlurRenderEffect(
                                size = androidx.compose.ui.geometry.Size(layerSize.width.toFloat(), layerSize.height.toFloat()),
                                maxRadius = 22.dp.toPx(),
                                startYFraction = 0.62f,
                                endYFraction = 1f,
                                startIntensity = 0f,
                                endIntensity = 1f,
                            )
                        }
                    },
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.35f),
                        0.4f to Color.Black.copy(alpha = 0.15f),
                        0.7f to Color.Black.copy(alpha = 0.6f),
                        1f to Color.Black,
                    )
                )
            )
        }

        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(top = 18.dp, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DialText(
                text = when {
                    ringing -> "Incoming call"
                    call.state == Call.STATE_DIALING || call.state == Call.STATE_CONNECTING -> "Calling…"
                    held -> "On hold"
                    else -> "Ongoing call"
                },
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
                        text = avatarLetter(displayName, call.number),
                        style = IosTypography.largeTitle,
                        color = colors.secondaryContent,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            DialText(
                text = displayName,
                style = IosTypography.largeTitle,
                color = colors.content,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (call.number.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                DialText(text = call.number, style = IosTypography.subheadline, color = colors.secondaryContent)
            }
            if (active && !ringing) {
                Spacer(Modifier.height(6.dp))
                DialText(text = formatElapsed(elapsed), style = IosTypography.footnote, color = colors.secondaryContent)
            }
        }

        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        ) {
            if (keypadOpen) {
                AnimatedVisibility(
                    visible = keypadOpen,
                    enter = slideInVertically(spring(dampingRatio = 0.85f, stiffness = 420f)) { it } + fadeIn(tween(140)),
                    exit = slideOutVertically(spring(dampingRatio = 0.9f, stiffness = 400f)) { it } + fadeOut(tween(120)),
                ) {
                    DtmfPad(
                        entered = entered,
                        callLabel = if (newCallMode) "Call" else null,
                        onDigit = ::pressDigit,
                        onCall = {
                            if (entered.isNotBlank()) placeCall(context, entered)
                            keypadOpen = false
                            entered = ""
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            if (ringing) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    Box(
                        Modifier.size(76.dp).clip(CircleShape).background(EndCallRed).clickable {
                            CallRegistry.decline(call.call)
                            onDismiss()
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("phone.down.fill", contentDescription = "Decline", size = 32.dp, tint = Color.White)
                    }
                    Box(
                        Modifier.size(76.dp).clip(CircleShape).background(AnswerGreen).clickable {
                            CallRegistry.answer(call.call)
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("phone.fill", contentDescription = "Answer", size = 32.dp, tint = Color.White)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CallControl("mic.slash.fill", "Mute", active = muted) { CallRegistry.mute(!muted) }
                    CallControl("circle.grid.3x3.fill", "Keypad", active = keypadOpen) {
                        keypadOpen = !keypadOpen
                        if (!keypadOpen) {
                            entered = ""
                            newCallMode = false
                        }
                    }
                    CallControl("speaker.wave.2.fill", "Speaker", active = speaker) {
                        CallRegistry.setSpeaker(!speaker)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    val other = CallRegistry.calls.firstOrNull { it.call !== call.call && it.state != Call.STATE_DISCONNECTED }
                    if (other != null) {
                        CallControl("arrow.triangle.merge", "Merge") {
                            CallRegistry.merge(call.call, other.call)
                        }
                    } else {
                        CallControl("person.badge.plus", "Add call") {
                            keypadOpen = true
                            newCallMode = true
                            entered = ""
                        }
                    }
                    CallControl("pause.fill", "Hold", active = held) { CallRegistry.toggleHold(call.call) }
                    CallControl("record.circle", "Record", active = recording) {
                        if (recording) {
                            stopRecording()
                        } else if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startRecording()
                        } else {
                            recordPermission.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                }
                Spacer(Modifier.height(22.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(76.dp).clip(CircleShape).background(EndCallRed).clickable {
                            stopRecording()
                            CallRegistry.end(call.call)
                            onDismiss()
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        SfIcon("phone.down.fill", contentDescription = "End call", size = 32.dp, tint = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControl(icon: String, label: String, active: Boolean = false, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassSurface(modifier = Modifier.size(62.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClick) {
            SfIcon(icon, contentDescription = label, size = 24.dp, tint = if (active) DialGreen else colors.content)
        }
        Spacer(Modifier.height(6.dp))
        DialText(label, style = IosTypography.caption2, color = if (active) DialGreen else colors.secondaryContent)
    }
}

@Composable
private fun DtmfPad(
    entered: String,
    callLabel: String?,
    onDigit: (Char) -> Unit,
    onCall: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        DialText(
            text = entered.ifEmpty { " " },
            style = IosTypography.title2,
            color = colors.content,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
        Spacer(Modifier.height(10.dp))
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                row.forEach { digit ->
                    GlassSurface(
                        modifier = Modifier.size(58.dp),
                        shape = CircleShape,
                        emphasis = GlassEmphasis.Regular,
                        onClick = { onDigit(digit[0]) },
                    ) {
                        DialText(digit, style = IosTypography.title2, color = colors.content)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        if (callLabel != null) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(DialGreen).clickable { onCall() },
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("phone.fill", contentDescription = callLabel, size = 28.dp, tint = Color.White)
                }
            }
        }
    }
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

private fun formatElapsed(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
