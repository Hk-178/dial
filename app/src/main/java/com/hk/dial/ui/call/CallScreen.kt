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
fun CallScreen(call: TelecomCall, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val clipboard = LocalClipboardManager.current
    val gpuMode = PerfMode.effective

    // Shared directory: contacts and call log indexed by E.164, using this call's SIM country.
    val directory by NumberDirectory.get(context).snapshot.collectAsState()
    val identity = directory.identityFor(call.number, call.countryIso, fallbackName = call.name)
    val contactId = identity.contactId
    val displayName = identity.name ?: call.number
    val photoUri = identity.photoUri ?: call.photoUri

    val wallpaper by produceState<ImageBitmap?>(null, contactId) {
        value = withContext(Dispatchers.IO) {
            CallWallpaperStore.readForContact(context, contactId)?.let { bytes ->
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
    val dialing = call.state == Call.STATE_DIALING || call.state == Call.STATE_CONNECTING
    val selectingAccount = call.state == Call.STATE_SELECT_PHONE_ACCOUNT
    val conference = call.isConference
    // Every call is timed from its own connectedAt, not from when this screen opened.
    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            delay(500)
        }
    }

    fun elapsedSeconds(connectedAt: Long?): Int =
        connectedAt?.let { ((nowMillis - it) / 1000).toInt().coerceAtLeast(0) } ?: 0

    val muted = CallRegistry.muted
    var keypadOpen by remember { mutableStateOf(false) }
    var addCallOpen by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var newCallMode by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf("") }
    var conferenceExpanded by remember { mutableStateOf(false) }
    // DTMF is played while a key is down and stopped on release, after a minimum length.
    var pressedDigit by remember { mutableStateOf<Char?>(null) }
    var pressedAt by remember { mutableStateOf(0L) }
    var dtmfStopJob by remember { mutableStateOf<Job?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingStart by remember { mutableStateOf(0L) }
    var recordingUri by remember { mutableStateOf<Uri?>(null) }
    var recordingFd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var autoRecordAttempted by remember { mutableStateOf(false) }
    var showRolePrompt by remember { mutableStateOf(false) }
    var speakerMenuOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    // 0 = incoming two-button layout, 1 = merged End pill / ongoing layout.
    var answerCommitted by remember { mutableStateOf(!ringing) }
    // Set while a decline/end is in flight, so a fast second tap can neither
    // answer a call being rejected nor end one being answered.
    var ending by remember { mutableStateOf(false) }
    val answerMorph = remember { Animatable(if (ringing) 0f else 1f) }
    // 0 = normal call header + on-hold bar, 1 = single "Conference call" title.
    val conferenceMorph = remember { Animatable(if (conference) 1f else 0f) }
    val scope = rememberCoroutineScope()

    // Other live calls, excluding conference children already represented by their parent.
    val otherCalls = CallRegistry.calls.filter {
        it.call !== call.call &&
            it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING &&
            it.parentId == null &&
            runCatching { it.call.parent == null }.getOrDefault(true)
    }
    val backgroundCall = otherCalls.firstOrNull { it.state == Call.STATE_HOLDING }
        ?: otherCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
        ?: otherCalls.firstOrNull()
    val conferenceParticipants = if (call.isConference) CallRegistry.conferenceChildren(call) else emptyList()
    // Keep the last visible caller / participant snapshots so the merge and drop
    // animations have something to fade and travel even after Telecom drops them.
    var transitionBackgroundCall by remember { mutableStateOf(backgroundCall) }
    var transitionParticipants by remember { mutableStateOf(conferenceParticipants) }
    // Freeze the background seed across conference transitions so dropping one
    // caller does not flash the wallpaper. Timing comes from the call itself.
    var stableBackgroundNumber by remember { mutableStateOf(call.number) }
    // A call arriving during a call gets the incoming caller's wallpaper and
    // slides its header in instead of popping over the ongoing call.
    LaunchedEffect(ringing, call.number) { if (ringing) stableBackgroundNumber = call.number }
    val incomingSlide = remember { Animatable(1f) }
    LaunchedEffect(ringing) {
        if (ringing) {
            incomingSlide.snapTo(0f)
            if (gpuMode.minimalAnimations) incomingSlide.snapTo(1f)
            else incomingSlide.animateTo(1f, morphSpec(gpuMode))
        } else {
            incomingSlide.snapTo(1f)
        }
    }
    LaunchedEffect(backgroundCall, conference) {
        // Keep the last caller only during a conference transition; a waiting
        // call that ends unanswered must clear the bar, not stay as "Swap".
        if (backgroundCall != null) transitionBackgroundCall = backgroundCall
        else if (!conference) transitionBackgroundCall = null
    }
    LaunchedEffect(conferenceParticipants) {
        if (conferenceParticipants.isNotEmpty()) transitionParticipants = conferenceParticipants
    }

    // Proximity screen-off only while talking on the earpiece and no in-call
    // picker/pad covers the screen. Speaker, wired headset and Bluetooth leave
    // the screen alone; the lock is always released on route change and dispose.
    val proximityWakeLock = remember {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching {
            power?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "Dial:proximity")
                ?.apply { setReferenceCounted(false) }
        }.getOrNull()
    }
    val proximityActive = !ringing && !dialing && !keypadOpen && !showContactPicker &&
        !moreOpen && !speakerMenuOpen &&
        (active || held) && CallRegistry.audioRoute == CallAudioState.ROUTE_EARPIECE
    DisposableEffect(proximityActive) {
        if (proximityActive) runCatching { proximityWakeLock?.acquire() }
        onDispose {
            runCatching { if (proximityWakeLock?.isHeld == true) proximityWakeLock.release() }
        }
    }

    fun startAnswer() {
        if (answerCommitted || ending || !ringing) return
        // Commit the answer first; the merge animation only starts once Telecom
        // accepted it, and the two buttons separate again if it did not.
        if (!CallRegistry.answer(call.call)) {
            Toast.makeText(context, "Could not answer the call", Toast.LENGTH_SHORT).show()
            scope.launch { answerMorph.animateTo(0f, morphSpec(gpuMode)) }
            return
        }
        answerCommitted = true
        if (gpuMode.minimalAnimations) {
            scope.launch { answerMorph.snapTo(1f) }
        } else {
            scope.launch { answerMorph.animateTo(1f, morphSpec(gpuMode)) }
        }
    }

    LaunchedEffect(ringing) {
        if (ringing) {
            answerCommitted = false
            answerMorph.snapTo(0f)
        } else if (answerMorph.value < 1f) {
            // The call is no longer ringing - it may have been answered from the
            // overlay or the notification - so always finish the merge. Otherwise
            // the incoming layout would stay on screen with a dead Answer button.
            answerCommitted = true
            if (gpuMode.minimalAnimations) answerMorph.snapTo(1f)
            else answerMorph.animateTo(1f, morphSpec(gpuMode))
        }
    }

    // Answering can be silently ignored (e.g. the call was already gone). If the
    // call is still ringing a few seconds later, undo the merge.
    LaunchedEffect(answerCommitted, ringing) {
        if (!answerCommitted || !ringing) return@LaunchedEffect
        delay(4000)
        if (answerCommitted && ringing) {
            answerCommitted = false
            answerMorph.animateTo(0f, morphSpec(gpuMode))
        }
    }

    // A decline/end that never lands would otherwise leave the buttons dead.
    LaunchedEffect(ending) {
        if (!ending) return@LaunchedEffect
        delay(3000)
        ending = false
    }

    LaunchedEffect(conference) {
        val target = if (conference) 1f else 0f
        if (gpuMode.minimalAnimations) {
            conferenceMorph.snapTo(target)
        } else {
            conferenceMorph.animateTo(target, morphSpec(gpuMode))
        }
        stableBackgroundNumber = call.number
        if (!conference) {
            conferenceExpanded = false
            transitionBackgroundCall = null
            transitionParticipants = emptyList()
        }
    }

    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun requestDefaultDialer() {
        val manager = roleManager
        if (manager == null || runCatching { manager.isRoleHeld(RoleManager.ROLE_DIALER) }.getOrDefault(false)) return
        val intent = runCatching { manager.createRequestRoleIntent(RoleManager.ROLE_DIALER) }.getOrNull() ?: return
        roleLauncher.launch(intent)
    }

    val keypadTonesEnabled = remember { context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE).getBoolean("keypad_tones", true) }
    DisposableEffect(Unit) {
        onDispose {
            DialTonePlayer.stop()
            if (!newCallMode) runCatching { CallRegistry.stopDtmf(call.call) }
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            runCatching { recordingFd?.close() }
            CallRecordingStore.discard(context, recordingUri)
        }
    }

    fun finishDigitTone(digit: Char) {
        if (pressedDigit != digit) return
        pressedDigit = null
        DialTonePlayer.stop()
        if (!newCallMode) CallRegistry.stopDtmf(call.call)
    }

    fun startDigitTone(digit: Char) {
        dtmfStopJob?.cancel()
        dtmfStopJob = null
        if (pressedDigit != null) {
            DialTonePlayer.stop()
            if (!newCallMode) CallRegistry.stopDtmf(call.call)
        }
        entered += digit
        pressedDigit = digit
        pressedAt = SystemClock.uptimeMillis()
        if (keypadTonesEnabled) DialTonePlayer.start(digit)
        if (!newCallMode) CallRegistry.playDtmf(call.call, digit)
    }

    fun stopDigitTone() {
        val digit = pressedDigit ?: return
        val elapsed = SystemClock.uptimeMillis() - pressedAt
        val remaining = MIN_DTMF_MILLIS - elapsed
        if (remaining > 0) {
            dtmfStopJob = scope.launch {
                delay(remaining)
                finishDigitTone(digit)
            }
        } else {
            finishDigitTone(digit)
        }
    }

    fun cancelDigitTone() {
        dtmfStopJob?.cancel()
        dtmfStopJob = null
        if (pressedDigit != null) {
            pressedDigit = null
            DialTonePlayer.stop()
            if (!newCallMode) CallRegistry.stopDtmf(call.call)
        }
    }

    fun stopRecording() {
        val activeRecorder = recorder ?: return
        runCatching { activeRecorder.stop() }
        runCatching { activeRecorder.release() }
        runCatching { recordingFd?.close() }
        val duration = (SystemClock.elapsedRealtime() - recordingStart).coerceAtLeast(0)
        recorder = null
        recordingFd = null
        recording = false
        recordingStart = 0L
        recordingUri?.let { CallRecordingStore.finalize(context, it, duration) }
        recordingUri = null
        Toast.makeText(context, "Recording saved to Recordings", Toast.LENGTH_SHORT).show()
    }

    fun startRecording() {
        val uri = CallRecordingStore.createPending(context, call.number)
        if (uri == null) {
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
            return
        }
        val descriptor = CallRecordingStore.openForWrite(context, uri)
        if (descriptor == null) {
            CallRecordingStore.discard(context, uri)
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
            return
        }
        recordingFd = descriptor
        fun tryStart(source: Int, fd: ParcelFileDescriptor): MediaRecorder {
            return MediaRecorder(context).apply {
                setAudioSource(source)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setOutputFile(fd.fileDescriptor)
                prepare()
                start()
            }
        }

        val started = runCatching { tryStart(MediaRecorder.AudioSource.VOICE_RECOGNITION, descriptor) }
            .recoverCatching {
                runCatching { descriptor.close() }
                val fd2 = CallRecordingStore.openForWrite(context, uri)
                    ?: throw IllegalStateException("Could not reopen recording file")
                recordingFd = fd2
                tryStart(MediaRecorder.AudioSource.MIC, fd2)
            }
        if (started.isSuccess) {
            recorder = started.getOrNull()
            recordingUri = uri
            recordingStart = SystemClock.elapsedRealtime()
            recording = true
            Toast.makeText(context, "Recording started", Toast.LENGTH_SHORT).show()
        } else {
            runCatching { recordingFd?.close() }
            CallRecordingStore.discard(context, uri)
            recordingUri = null
            recordingFd = null
            Toast.makeText(context, "Could not start recording", Toast.LENGTH_SHORT).show()
        }
    }

    val recordPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        when {
            result[Manifest.permission.RECORD_AUDIO] != true ->
                Toast.makeText(context, "Microphone permission is needed to record", Toast.LENGTH_SHORT).show()
            CallRecordingStore.storagePermissions().any { result[it] != true } ->
                Toast.makeText(context, "Storage permission is needed to save recordings", Toast.LENGTH_SHORT).show()
            else -> startRecording()
        }
    }

    fun toggleRecording() {
        if (recording) {
            stopRecording()
            return
        }
        when {
            !CallRecordingStore.hasMicrophonePermission(context) -> {
                Toast.makeText(context, "Microphone permission is needed to record", Toast.LENGTH_SHORT).show()
                recordPermissions.launch(
                    arrayOf(Manifest.permission.RECORD_AUDIO, *CallRecordingStore.storagePermissions())
                )
            }
            !CallRecordingStore.hasStoragePermission(context) -> {
                Toast.makeText(context, "Storage permission is needed to save recordings", Toast.LENGTH_SHORT).show()
                recordPermissions.launch(CallRecordingStore.storagePermissions())
            }
            else -> startRecording()
        }
    }

    val autoRecordEnabled = remember {
        context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE).getBoolean("auto_record_calls", false)
    }
    LaunchedEffect(active, autoRecordEnabled) {
        if (active && autoRecordEnabled && !recording && !autoRecordAttempted) {
            autoRecordAttempted = true
            if (CallRecordingStore.hasMicrophonePermission(context) && CallRecordingStore.hasStoragePermission(context)) {
                startRecording()
            }
        }
    }

    fun openKeypad(addCall: Boolean) {
        addCallOpen = addCall
        newCallMode = addCall
        keypadOpen = true
    }

    fun closeKeypad() {
        cancelDigitTone()
        keypadOpen = false
        addCallOpen = false
        showContactPicker = false
        newCallMode = false
        entered = ""
    }

    fun addNumber(number: String) {
        if (number.isBlank()) return
        if (!runCatching { roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)) {
            showRolePrompt = true
            return
        }
        placeCall(context, number)
        closeKeypad()
    }

    BackHandler(enabled = keypadOpen || showRolePrompt || moreOpen || speakerMenuOpen) {
        when {
            showRolePrompt -> showRolePrompt = false
            moreOpen -> moreOpen = false
            speakerMenuOpen -> speakerMenuOpen = false
            keypadOpen -> closeKeypad()
        }
    }

    // More menu: Merge/Swap with two separate calls, Add call/Hold with one,
    // and in a conference Add call plus Swap/Merge only when another call allows it.
    val moreItems = buildList {
        if (conference) {
            add(CallMenuAction("Add call", "person.badge.plus") { showContactPicker = true })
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
            add(CallMenuAction("Add call", "person.badge.plus") { showContactPicker = true })
            add(
                CallMenuAction(
                    label = if (held) "Resume" else "Hold",
                    symbol = if (held) "play.fill" else "pause.fill",
                ) { CallRegistry.toggleHold(call.call) },
            )
        }
    }

    // Speaker menu lists every available output; it is only used when a
    // Bluetooth device exists, otherwise the Speaker button toggles directly.
    val bluetoothAvailable = CallRegistry.bluetoothDevices.isNotEmpty()
    val audioItems = buildList {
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

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Live keypad blur is a Full-only effect; Reduced and Minimum skip it.
        val contentBlur = if (keypadOpen && !gpuMode.disableBackdropCapture) 10.dp else 0.dp
        Box(
            Modifier
                .fillMaxSize()
                .blur(contentBlur),
        ) {
            CallBackground(
                wallpaper = wallpaper,
                photo = photo,
                number = stableBackgroundNumber,
                modifier = Modifier.fillMaxSize(),
            )

            val conferenceStart = if (conference) CallRegistry.conferenceConnectedAt(call) else null
            CallLayout(
                name = displayName,
                number = call.number,
                status = when {
                    conference -> conferenceStart?.let { formatElapsed(elapsedSeconds(it)) } ?: "Conference call"
                    held -> call.connectedAt?.let { "On hold · ${formatElapsed(elapsedSeconds(it))}" } ?: "On hold"
                    call.connectedAt != null -> formatElapsed(elapsedSeconds(call.connectedAt))
                    else -> "Ongoing call"
                },
                isWifi = call.isWifi,
                hasLargeImage = hasLargeImage,
                headerLabel = when {
                    ringing -> "Incoming call"
                    selectingAccount -> "Choose a SIM"
                    dialing -> "Calling…"
                    held -> "On hold"
                    else -> "Ongoing call"
                },
                showIncomingHeader = ringing || dialing || selectingAccount || answerMorph.value < 1f,
                answerProgress = answerMorph.value,
                incomingSlide = incomingSlide.value,
                conference = conference,
                conferenceProgress = conferenceMorph.value,
                participants = conferenceParticipants,
                fallbackParticipants = transitionParticipants,
                conferenceExpanded = conferenceExpanded,
                onToggleConference = { conferenceExpanded = !conferenceExpanded },
                nowMillis = nowMillis,
                ending = ending,
                backgroundCall = transitionBackgroundCall,
                onSwapBackground = { other ->
                    if (other.state == Call.STATE_RINGING) CallRegistry.answer(other.call)
                    else CallRegistry.toggleHold(other.call)
                },
                muted = muted,
                recording = recording,
                recordEnabled = call.state == Call.STATE_ACTIVE,
                speakerActive = CallRegistry.audioRoute == CallAudioState.ROUTE_SPEAKER,
                showButtons = !keypadOpen,
                showControls = !dialing && !selectingAccount,
                onMute = { CallRegistry.mute(!muted) },
                onRecord = ::toggleRecording,
                moreExpanded = moreOpen,
                onMoreExpandedChange = { moreOpen = it },
                moreItems = moreItems,
                speakerMenuExpanded = speakerMenuOpen,
                onSpeakerMenuExpandedChange = { speakerMenuOpen = it },
                audioItems = audioItems,
                bluetoothAvailable = bluetoothAvailable,
                onToggleSpeaker = {
                    CallRegistry.setSpeaker(CallRegistry.audioRoute != CallAudioState.ROUTE_SPEAKER)
                },
                onDialPad = { openKeypad(addCall = false) },
                onEndOrDecline = {
                    if (!ending) {
                        ending = true
                        if (ringing && !answerCommitted) {
                            CallRegistry.decline(call.call)
                        } else {
                            stopRecording()
                            CallRegistry.end(call.call)
                        }
                        onDismiss()
                    }
                },
                onAnswer = ::startAnswer,
            )
        }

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
                entered = entered,
                addCallMode = addCallOpen,
                onDigitPress = ::startDigitTone,
                onDigitRelease = ::stopDigitTone,
                onBackspace = { entered = entered.dropLast(1) },
                onCopy = { if (entered.isNotBlank()) clipboard.setText(AnnotatedString(entered)) },
                onCut = {
                    if (entered.isNotBlank()) {
                        clipboard.setText(AnnotatedString(entered))
                        entered = ""
                    }
                },
                onPaste = {
                    val pasted = clipboard.getText()?.text?.filter { it.isDigit() || it in "*#+" }.orEmpty()
                    if (pasted.isNotBlank()) entered += pasted
                },
                onCall = { if (entered.isNotBlank()) addNumber(entered) else closeKeypad() },
                onOpenContacts = { showContactPicker = true },
                onEndCall = {
                    stopRecording()
                    CallRegistry.end(call.call)
                    onDismiss()
                },
                onClose = ::closeKeypad,
            )
        }

        AnimatedVisibility(
            visible = showContactPicker,
            enter = slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = 380f)) { it } + fadeIn(),
            exit = slideOutHorizontally(spring(dampingRatio = 0.9f, stiffness = 360f)) { it } + fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            AddCallContactPicker(
                onClose = { showContactPicker = false },
                onPick = ::addNumber,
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
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable { showRolePrompt = false },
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
                            GlasmioButton(onClick = { showRolePrompt = false }) {
                                DialText("Not now", style = IosTypography.body, color = colors.content)
                            }
                            GlasmioButton(onClick = {
                                showRolePrompt = false
                                requestDefaultDialer()
                            }) {
                                DialText("Set default", style = IosTypography.body, color = DialGreen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DtmfPad(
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
private fun AddCallContactPicker(onClose: () -> Unit, onPick: (String) -> Unit) {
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
private const val CallGlassTint = 0.78f

private fun morphSpec(mode: com.hk.dial.ui.scale.GpuMode): AnimationSpec<Float> = when {
    mode.minimalAnimations -> tween(0)
    mode.shortTransitions -> tween(140, easing = FastOutSlowInEasing)
    else -> spring(dampingRatio = 0.84f, stiffness = 320f)
}

@Composable
private fun AnswerButton(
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
private fun EndCallPill(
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
private fun SimPicker(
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
private fun DtmfKey(digit: String, onPress: () -> Unit, onRelease: () -> Unit) {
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
private fun OnHoldBar(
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
private fun ConferenceParticipants(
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
private fun ConferenceParticipant(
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
private fun ConferenceAction(label: String, destructive: Boolean = false, onClick: () -> Unit) {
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
@Composable
private fun PercentLayout(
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
private fun CallLayout(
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
private data class CallMenuAction(
    val label: String,
    val symbol: String,
    val checked: Boolean? = null,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

/**
 * The same GlasmioMenu used in Recents, anchored to its own button. The button
 * sits near the bottom of the call screen, so the menu opens upward.
 */
@Composable
private fun CallMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<CallMenuAction>,
    enabled: Boolean,
    symbol: String,
    label: String,
    active: Boolean = false,
) {
    GlasmioMenu(
        expanded = expanded,
        onExpandedChange = onExpandedChange,
        itemCount = items.size,
        anchor = { open ->
            OngoingCallButton(
                symbol,
                label,
                active = active,
                enabled = enabled,
                onClick = open,
            )
        },
    ) { _, close ->
        items.forEach { item ->
            GlasmioMenuItem(
                title = item.label,
                onClick = {
                    close()
                    item.onClick()
                },
                systemName = item.symbol,
                checked = item.checked,
                enabled = item.enabled,
            )
        }
    }
}

@Composable
private fun ConferenceTitle(expanded: Boolean, enabled: Boolean, onToggle: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier.clickable(enabled = enabled, onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DialText(
            text = "Conference call",
            style = IosTypography.largeTitle,
            fontSize = 38.sp,
            color = colors.content,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.width(8.dp))
        SfIcon(
            if (expanded) "chevron.up" else "chevron.down",
            contentDescription = if (expanded) "Collapse conference" else "Expand conference",
            size = 18.dp,
            tint = colors.secondaryContent,
        )
    }
}

/** One line, bold, shrinking from 38sp until it fits. */
@Composable
private fun ShrinkToFitName(name: String, modifier: Modifier = Modifier) {
    val colors = LocalGlassColors.current
    var fontSize by remember(name) { mutableStateOf(38.sp) }
    BasicText(
        text = name.ifBlank { "Unknown" },
        modifier = modifier,
        style = IosTypography.largeTitle.copy(
            color = colors.content,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            textAlign = TextAlign.Center,
        ),
        maxLines = 1,
        overflow = TextOverflow.Visible,
        onTextLayout = { result ->
            if (result.didOverflowWidth && fontSize.value > 20f) {
                fontSize = (fontSize.value - 2f).coerceAtLeast(20f).sp
            }
        },
    )
}

@Composable
private fun VowifiBadge() {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.14f))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        DialText("VoWiFi", style = IosTypography.caption2, fontSize = 10.sp, color = colors.secondaryContent)
    }
}

@Composable
private fun OngoingCallButton(
    symbol: String,
    label: String,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Column(
        modifier = modifier.width(72.dp).alpha(if (enabled) 1f else 0.4f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        GlassSurface(
            modifier = Modifier.size(70.dp),
            shape = CircleShape,
            emphasis = if (active) GlassEmphasis.Prominent else GlassEmphasis.Regular,
            enabled = enabled,
            onClick = onClick,
        ) {
            SfIcon(symbol, contentDescription = label, size = 26.dp, tint = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        DialText(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            fontSize = 14.sp,
            color = colors.secondaryContent,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/**
 * Ongoing/incoming background: a custom wallpaper stays sharp; otherwise the
 * contact photo is heavily blurred, or a seeded blurred texture is generated.
 */
@Composable
private fun CallBackground(
    wallpaper: ImageBitmap?,
    photo: ImageBitmap?,
    number: String,
    modifier: Modifier = Modifier,
) {
    val mode = PerfMode.effective
    Box(modifier.background(Color.Black)) {
        when {
            wallpaper != null -> {
                Image(
                    bitmap = wallpaper,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                // Only a light gradient for text/button readability; no blur or texture.
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.28f),
                            0.3f to Color.Transparent,
                            0.65f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.38f),
                        )
                    )
                )
            }
            photo != null && photo.width >= 512 -> {
                if (mode.preRenderedBackground) {
                    // Minimum: no live blur, just an opaque surface.
                    Box(Modifier.fillMaxSize().background(Color(0xFF121214)))
                } else {
                    Image(
                        bitmap = photo,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().blur(if (mode.shortTransitions) 45.dp else 60.dp),
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.22f)))
                }
            }
            else -> {
                val texture by rememberGeneratedCallTexture(number)
                val loadedTexture = texture
                if (loadedTexture != null) {
                    Image(
                        bitmap = loadedTexture,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private val callTextureCache = LruCache<String, ImageBitmap>(6)

@Composable
private fun rememberGeneratedCallTexture(number: String): androidx.compose.runtime.State<ImageBitmap?> {
    val key = number.ifBlank { "unknown" }
    return produceState(initialValue = callTextureCache.get(key), key1 = key) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                generateCallTexture(key).also { callTextureCache.put(key, it) }
            }
        }
    }
}

/** 5-7 soft colour blobs, heavily blurred, faint grain and a 35% black overlay. */
private fun generateCallTexture(
    seed: String,
    width: Int = 540,
    height: Int = 1170,
): ImageBitmap {
    val random = Random(seed.hashCode().toLong())
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(android.graphics.Color.rgb(16, 16, 18))
    val palette = intArrayOf(
        android.graphics.Color.rgb(40, 40, 44),   // dark charcoal
        android.graphics.Color.rgb(24, 34, 52),   // navy
        android.graphics.Color.rgb(50, 38, 30),   // brown
        android.graphics.Color.rgb(46, 30, 40),   // muted plum
    )
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter = BlurMaskFilter(width * 0.18f, BlurMaskFilter.Blur.NORMAL)
    }
    repeat(5 + random.nextInt(3)) {
        paint.color = palette[random.nextInt(palette.size)]
        paint.alpha = 170 + random.nextInt(70)
        canvas.drawCircle(
            random.nextFloat() * width,
            random.nextFloat() * height,
            width * (0.22f + random.nextFloat() * 0.28f),
            paint,
        )
    }
    val grain = Paint().apply {
        color = android.graphics.Color.WHITE
        alpha = 10
    }
    repeat(width * height / 1200) {
        canvas.drawPoint(random.nextFloat() * width, random.nextFloat() * height, grain)
    }
    canvas.drawColor(android.graphics.Color.argb((255 * 0.35f).toInt(), 0, 0, 0))
    return bitmap.asImageBitmap()
}

private const val MIN_DTMF_MILLIS = 130L

private fun formatElapsed(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
