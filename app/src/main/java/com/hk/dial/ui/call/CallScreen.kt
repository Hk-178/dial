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
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.unit.dp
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
    var conferenceExpanded by remember { mutableStateOf(true) }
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
    var audioPickerOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    var answering by remember { mutableStateOf(false) }
    val answerProgress = remember { Animatable(0f) }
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

    // Proximity screen-off only while talking on the earpiece. Speaker, wired
    // headset and Bluetooth leave the screen alone; the lock is always released
    // on route change and when the call surface goes away.
    val proximityWakeLock = remember {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching {
            power?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "Dial:proximity")
                ?.apply { setReferenceCounted(false) }
        }.getOrNull()
    }
    val proximityActive = !ringing && !dialing && (active || held) &&
        CallRegistry.audioRoute == CallAudioState.ROUTE_EARPIECE
    DisposableEffect(proximityActive) {
        if (proximityActive) runCatching { proximityWakeLock?.acquire() }
        onDispose {
            runCatching { if (proximityWakeLock?.isHeld == true) proximityWakeLock.release() }
        }
    }

    fun startAnswer() {
        if (answering) return
        if (gpuMode.minimalAnimations) {
            CallRegistry.answer(call.call)
            return
        }
        answering = true
        scope.launch {
            answerProgress.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 300f))
            CallRegistry.answer(call.call)
        }
    }

    LaunchedEffect(ringing) {
        if (!ringing && answering) {
            answering = false
            answerProgress.snapTo(0f)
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

    BackHandler(enabled = keypadOpen || showRolePrompt || moreOpen || audioPickerOpen) {
        when {
            showRolePrompt -> showRolePrompt = false
            moreOpen -> moreOpen = false
            audioPickerOpen -> audioPickerOpen = false
            keypadOpen -> closeKeypad()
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
                number = call.number,
                modifier = Modifier.fillMaxSize(),
            )

            if (!ringing && !answering && !dialing && !selectingAccount) {
                OngoingCallLayout(
                    name = if (conference) "Conference call" else displayName,
                    location = if (conference && call.number.isBlank()) {
                        "${conferenceParticipants.size} participants"
                    } else {
                        call.number
                    },
                    status = when {
                        held -> call.connectedAt?.let { "On hold · ${formatElapsed(elapsedSeconds(it))}" } ?: "On hold"
                        call.connectedAt != null -> formatElapsed(elapsedSeconds(call.connectedAt))
                        else -> "Ongoing call"
                    },
                    isWifi = call.isWifi,
                    conference = conference,
                    participants = conferenceParticipants,
                    conferenceExpanded = conferenceExpanded,
                    onToggleConference = { conferenceExpanded = !conferenceExpanded },
                    nowMillis = nowMillis,
                    muted = muted,
                    recording = recording,
                    recordEnabled = call.state == Call.STATE_ACTIVE,
                    speakerActive = CallRegistry.audioRoute == CallAudioState.ROUTE_SPEAKER,
                    showButtons = !keypadOpen,
                    onMute = { CallRegistry.mute(!muted) },
                    onRecord = ::toggleRecording,
                    onMore = { moreOpen = true },
                    onSpeaker = { audioPickerOpen = true },
                    onDialPad = { openKeypad(addCall = false) },
                    onEnd = {
                        stopRecording()
                        CallRegistry.end(call.call)
                        onDismiss()
                    },
                )
            } else {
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
                        selectingAccount -> "Choose a SIM"
                        dialing -> "Calling…"
                        held -> "On hold"
                        else -> "Ongoing call"
                    },
                    style = IosTypography.title3,
                    color = colors.content,
                    fontWeight = FontWeight.Medium,
                )
                if (!hasLargeImage && !conference) {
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
                if (conference) {
                    ConferenceHeader(
                        participants = CallRegistry.conferenceChildren(call),
                        expanded = conferenceExpanded,
                        onToggle = { conferenceExpanded = !conferenceExpanded },
                        nowMillis = nowMillis,
                    )
                    if (call.connectedAt != null) {
                        Spacer(Modifier.height(6.dp))
                        DialText(
                            text = formatElapsed(elapsedSeconds(call.connectedAt)),
                            style = IosTypography.footnote,
                            color = colors.secondaryContent,
                        )
                    }
                } else {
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
                    if (!ringing && call.connectedAt != null) {
                        Spacer(Modifier.height(6.dp))
                        DialText(
                            text = formatElapsed(elapsedSeconds(call.connectedAt)),
                            style = IosTypography.footnote,
                            color = colors.secondaryContent,
                        )
                    }
                }
            }
            }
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

        if (!keypadOpen && (ringing || answering || dialing || selectingAccount)) {
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp),
            ) {
                Spacer(Modifier.height(16.dp))
                if (ringing || answering) {
                    IncomingCallButtons(
                        progress = answerProgress.value,
                        onDecline = {
                            CallRegistry.decline(call.call)
                            onDismiss()
                        },
                        onAnswer = ::startAnswer,
                    )
                    Spacer(Modifier.height(72.dp))
                } else if (dialing || selectingAccount) {
                    // The new outgoing call owns the screen; the first call stays in a small bar.
                    backgroundCall?.let { other ->
                        OnHoldBar(call = other, nowMillis = nowMillis) {
                            CallRegistry.toggleHold(other.call)
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        RoundCallButton(
                            symbol = "phone.down.fill",
                            label = "End call",
                            size = 76.dp,
                            onClick = {
                                stopRecording()
                                CallRegistry.end(call.call)
                                onDismiss()
                            },
                        )
                    }
                }
            }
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

        if (moreOpen) {
            val mergeTarget = backgroundCall
            val mergeable = mergeTarget != null && CallRegistry.canMerge(call, mergeTarget)
            MoreMenu(
                primaryLabel = if (mergeable) "Merge" else "Add call",
                primarySymbol = if (mergeable) "arrow.triangle.merge" else "person.badge.plus",
                onPrimary = {
                    moreOpen = false
                    if (mergeTarget != null && mergeable) {
                        CallRegistry.merge(call.call, mergeTarget.call)
                    } else {
                        showContactPicker = true
                    }
                },
                holdLabel = when {
                    conference -> "Swap"
                    held -> "Resume"
                    else -> "Hold"
                },
                onHold = {
                    moreOpen = false
                    if (conference) {
                        if (call.call.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) {
                            CallRegistry.swapConference(call)
                        }
                    } else {
                        CallRegistry.toggleHold(call.call)
                    }
                },
                onDismiss = { moreOpen = false },
            )
        }

        if (audioPickerOpen) {
            AudioPicker(onDismiss = { audioPickerOpen = false })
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
private fun CallControl(icon: String, label: String, active: Boolean = false, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        GlassSurface(
            modifier = Modifier.size(62.dp),
            shape = CircleShape,
            emphasis = GlassEmphasis.Regular,
            onClick = onClick,
        ) {
            SfIcon(icon, contentDescription = label, size = 24.dp, tint = if (active) DialGreen else colors.content)
        }
        Spacer(Modifier.height(6.dp))
        DialText(label, style = IosTypography.caption2, color = if (active) DialGreen else colors.secondaryContent)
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
            RoundCallButton(
                symbol = "phone.down.fill",
                label = "End call",
                size = 76.dp,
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
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(modifier = Modifier.size(40.dp), shape = CircleShape, emphasis = GlassEmphasis.Regular, onClick = onClose) {
                SfIcon("xmark", contentDescription = "Cancel add call", size = 18.dp, tint = colors.content)
            }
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
        LazyColumn(Modifier.fillMaxSize()) {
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

@Composable
private fun IncomingCallButtons(
    progress: Float,
    onDecline: () -> Unit,
    onAnswer: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val pulse = remember { Animatable(1f) }
    val animate = !PerfMode.effective.minimalAnimations
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) {
            runCatching { pulse.animateTo(1.06f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
            runCatching { pulse.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 240f)) }
            delay(1050)
        }
    }
    val spread = 74.dp
    val drop = 72.dp
    Box(Modifier.fillMaxWidth().height(76.dp), contentAlignment = Alignment.Center) {
        GlassSurface(
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    // At rest the red button sits left; on answer both slide to the
                    // centre and drop down to the cut-button position.
                    translationX = (progress - 1f) * spread.toPx()
                    translationY = progress * drop.toPx()
                    val s = pulse.value + progress * 0.08f
                    scaleX = s
                    scaleY = s
                },
            shape = CircleShape,
            emphasis = GlassEmphasis.Prominent,
            navigationSurfaceColor = colors.destructive,
            onClick = onDecline,
        ) {
            SfIcon("phone.down.fill", contentDescription = "Decline", size = 32.dp, tint = Color.White)
        }
        GlassSurface(
            modifier = Modifier
                .size(76.dp)
                .graphicsLayer {
                    translationX = (1f - progress) * spread.toPx()
                    translationY = progress * drop.toPx()
                    val s = (pulse.value + progress * 0.08f) * (1f - progress * 0.35f)
                    scaleX = s
                    scaleY = s
                    alpha = 1f - progress
                },
            shape = CircleShape,
            emphasis = GlassEmphasis.Prominent,
            navigationSurfaceColor = DialGreen,
            enabled = progress < 0.4f,
            onClick = onAnswer,
        ) {
            SfIcon("phone.fill", contentDescription = "Answer", size = 32.dp, tint = Color.White)
        }
    }
}

@Composable
private fun RoundCallButton(
    symbol: String,
    label: String,
    size: androidx.compose.ui.unit.Dp = 76.dp,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    GlassSurface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        emphasis = GlassEmphasis.Prominent,
        navigationSurfaceColor = colors.destructive,
        onClick = onClick,
    ) {
        SfIcon(symbol, contentDescription = label, size = (size.value * 0.42f).dp, tint = Color.White)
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
private fun AudioPicker(onDismiss: () -> Unit) {
    val colors = LocalGlassColors.current
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            shape = RoundedCornerShape(22.dp),
            emphasis = GlassEmphasis.Regular,
        ) {
            Column(Modifier.padding(18.dp)) {
                DialText("Audio", style = IosTypography.headline, color = colors.content)
                Spacer(Modifier.height(6.dp))
                val route = CallRegistry.audioRoute
                val mask = CallRegistry.supportedRoutes
                if ((mask and (CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_WIRED_HEADSET)) != 0) {
                    AudioOption(
                        label = "Wired or earpiece",
                        symbol = "phone.fill",
                        selected = route == CallAudioState.ROUTE_EARPIECE ||
                            route == CallAudioState.ROUTE_WIRED_HEADSET,
                    ) {
                        CallRegistry.setAudioRoute(CallAudioState.ROUTE_WIRED_OR_EARPIECE)
                        onDismiss()
                    }
                }
                if ((mask and CallAudioState.ROUTE_SPEAKER) != 0) {
                    AudioOption(
                        label = "Speaker",
                        symbol = "speaker.wave.2.fill",
                        selected = route == CallAudioState.ROUTE_SPEAKER,
                    ) {
                        CallRegistry.setAudioRoute(CallAudioState.ROUTE_SPEAKER)
                        onDismiss()
                    }
                }
                if ((mask and CallAudioState.ROUTE_BLUETOOTH) != 0) {
                    val devices = CallRegistry.bluetoothDevices
                    if (devices.isEmpty()) {
                        AudioOption(
                            label = "Bluetooth",
                            symbol = "dot.radiowaves.left.and.right",
                            selected = route == CallAudioState.ROUTE_BLUETOOTH,
                        ) {
                            CallRegistry.setAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
                            onDismiss()
                        }
                    } else {
                        devices.forEach { device ->
                            val label = runCatching { device.name }.getOrNull()
                                ?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                            AudioOption(
                                label = label,
                                symbol = "dot.radiowaves.left.and.right",
                                selected = route == CallAudioState.ROUTE_BLUETOOTH &&
                                    CallRegistry.activeBluetoothDevice == device,
                            ) {
                                CallRegistry.requestBluetooth(device)
                                onDismiss()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioOption(label: String, symbol: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(symbol, contentDescription = null, size = 20.dp, tint = if (selected) DialGreen else colors.content)
        Spacer(Modifier.width(12.dp))
        DialText(label, style = IosTypography.body, color = colors.content, modifier = Modifier.weight(1f))
        if (selected) SfIcon("checkmark", contentDescription = "Selected", size = 18.dp, tint = DialGreen)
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
private fun OnHoldBar(call: TelecomCall, nowMillis: Long, onSwap: () -> Unit) {
    val colors = LocalGlassColors.current
    val title = call.name?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Ongoing call" }
    val seconds = call.connectedAt?.let { ((nowMillis - it) / 1000).toInt().coerceAtLeast(0) }
    Row(
        Modifier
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
                    append(if (call.state == Call.STATE_HOLDING) "On hold" else "Ongoing")
                    if (seconds != null) append(" · ${formatElapsed(seconds)}")
                },
                style = IosTypography.caption2,
                color = colors.secondaryContent,
            )
        }
        DialText("Swap", style = IosTypography.caption1, color = DialGreen)
    }
}

@Composable
private fun ConferenceHeader(
    participants: List<TelecomCall>,
    expanded: Boolean,
    onToggle: () -> Unit,
    nowMillis: Long,
    showTitle: Boolean = true,
) {
    val colors = LocalGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (showTitle) {
            Row(
                modifier = Modifier.clickable(onClick = onToggle),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DialText(
                    text = "Conference call",
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.SemiBold,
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
        val minimal = PerfMode.effective.minimalAnimations
        AnimatedVisibility(
            visible = expanded,
            enter = if (minimal) EnterTransition.None else fadeIn(),
            exit = if (minimal) ExitTransition.None else fadeOut(),
        ) {
            Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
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

@Composable
private fun OngoingCallLayout(
    name: String,
    location: String,
    status: String,
    isWifi: Boolean,
    conference: Boolean,
    participants: List<TelecomCall>,
    conferenceExpanded: Boolean,
    onToggleConference: () -> Unit,
    nowMillis: Long,
    muted: Boolean,
    recording: Boolean,
    recordEnabled: Boolean,
    speakerActive: Boolean,
    showButtons: Boolean,
    onMute: () -> Unit,
    onRecord: () -> Unit,
    onMore: () -> Unit,
    onSpeaker: () -> Unit,
    onDialPad: () -> Unit,
    onEnd: () -> Unit,
) {
    val colors = LocalGlassColors.current
    PercentLayout(
        fractions = listOf(0.16f, 0.21f, 0.27f, 0.42f, 0.67f, 0.81f),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Header
        if (conference) {
            ConferenceTitle(expanded = conferenceExpanded, onToggle = onToggleConference)
        } else {
            ShrinkToFitName(name, Modifier.fillMaxWidth().padding(horizontal = 28.dp))
        }
        DialText(
            text = location.ifBlank { "Unknown number" },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            style = IosTypography.body,
            fontSize = 18.sp,
            color = colors.secondaryContent,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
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

        // Middle: conference participants only; otherwise empty.
        if (conference && participants.isNotEmpty()) {
            ConferenceHeader(
                participants = participants,
                expanded = conferenceExpanded,
                onToggle = onToggleConference,
                nowMillis = nowMillis,
                showTitle = false,
            )
        } else {
            Spacer(Modifier)
        }

        // Buttons
        if (showButtons) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 30.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                OngoingCallButton("mic.slash.fill", "Mute", active = muted, onClick = onMute)
                OngoingCallButton("record.circle", "Record", active = recording, enabled = recordEnabled, onClick = onRecord)
                OngoingCallButton("ellipsis", "More", onClick = onMore)
            }
        } else {
            Spacer(Modifier)
        }
        if (showButtons) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 30.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                OngoingCallButton("speaker.wave.2.fill", "Speaker", active = speakerActive, onClick = onSpeaker)
                EndCallPill(onClick = onEnd)
                OngoingCallButton("circle.grid.3x3.fill", "Dial pad", onClick = onDialPad)
            }
        } else {
            Spacer(Modifier)
        }
    }
}

@Composable
private fun ConferenceTitle(expanded: Boolean, onToggle: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        modifier = Modifier.clickable(onClick = onToggle),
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
        Box(Modifier.size(70.dp)) {
            GlassSurface(
                modifier = Modifier.fillMaxSize(),
                shape = CircleShape,
                emphasis = if (active) GlassEmphasis.Prominent else GlassEmphasis.Regular,
                enabled = enabled,
                onClick = onClick,
            ) {
                SfIcon(symbol, contentDescription = label, size = 26.dp, tint = Color.White)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .border(
                        width = 0.8.dp,
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = 0.5f),
                            0.55f to Color.Transparent,
                        ),
                        shape = CircleShape,
                    ),
            )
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

@Composable
private fun EndCallPill(onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Box(
        modifier = Modifier
            .padding(top = 4.dp)
            .width(153.dp)
            .height(63.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(colors.destructive)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .border(
                    width = 0.8.dp,
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.4f),
                        0.6f to Color.Transparent,
                    ),
                    shape = RoundedCornerShape(999.dp),
                ),
        )
        SfIcon("phone.down.fill", contentDescription = "End call", size = 28.dp, tint = Color.White)
    }
}

@Composable
private fun MoreMenu(
    primaryLabel: String,
    primarySymbol: String,
    onPrimary: () -> Unit,
    holdLabel: String,
    onHold: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
            shape = RoundedCornerShape(20.dp),
            emphasis = GlassEmphasis.Regular,
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                MenuAction(primarySymbol, primaryLabel, onPrimary)
                MenuAction("pause.fill", holdLabel, onHold)
            }
        }
    }
}

@Composable
private fun MenuAction(symbol: String, label: String, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SfIcon(symbol, contentDescription = null, size = 20.dp, tint = colors.content)
        Spacer(Modifier.width(12.dp))
        DialText(label, style = IosTypography.body, color = colors.content)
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
                if (texture != null) {
                    Image(
                        bitmap = texture,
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
