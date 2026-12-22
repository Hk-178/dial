package com.hk.dial.ui.call

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioManager
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallAudioState
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.hk.dial.data.recordings.CallRecordingStore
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
import io.github.neoruaa.glasmio.ui.GlasmioButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */
@Composable
fun CallScreen(call: TelecomCall, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val clipboard = LocalClipboardManager.current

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
    var addCallOpen by remember { mutableStateOf(false) }
    var showContactPicker by remember { mutableStateOf(false) }
    var newCallMode by remember { mutableStateOf(false) }
    var entered by remember { mutableStateOf("") }
    var recording by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingStart by remember { mutableStateOf(0L) }
    var recordingUri by remember { mutableStateOf<Uri?>(null) }
    var recordingFd by remember { mutableStateOf<ParcelFileDescriptor?>(null) }
    var autoRecordAttempted by remember { mutableStateOf(false) }
    var layerSize by remember { mutableStateOf(IntSize.Zero) }
    var showRolePrompt by remember { mutableStateOf(false) }
    var answering by remember { mutableStateOf(false) }
    val answerProgress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun startAnswer() {
        if (answering) return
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

    val tone = remember { runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }.getOrNull() }
    val keypadTonesEnabled = remember { context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE).getBoolean("keypad_tones", true) }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { tone?.release() }
            runCatching { recorder?.stop() }
            runCatching { recorder?.release() }
            runCatching { recordingFd?.close() }
            CallRecordingStore.discard(context, recordingUri)
        }
    }

    fun pressDigit(digit: Char) {
        entered += digit
        if (newCallMode) {
            if (keypadTonesEnabled) runCatching { tone?.startTone(dtmfTone(digit), 90) }
        } else {
            if (keypadTonesEnabled) runCatching { tone?.startTone(dtmfTone(digit), 90) }
            CallRegistry.playDtmf(call.call, digit)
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

    BackHandler(enabled = keypadOpen || showRolePrompt) {
        when {
            showRolePrompt -> showRolePrompt = false
            keypadOpen -> closeKeypad()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        val contentBlur = if (keypadOpen) 10.dp else 0.dp
        Box(
            Modifier
                .fillMaxSize()
                .blur(contentBlur),
        ) {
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
        }

        AnimatedVisibility(
            visible = keypadOpen,
            enter = slideInVertically(spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
            exit = slideOutVertically(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMedium)) { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            DtmfPad(
                entered = entered,
                addCallMode = addCallOpen,
                onDigit = ::pressDigit,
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

        if (!keypadOpen) {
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
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        CallControl("mic.slash.fill", "Mute", active = muted) { CallRegistry.mute(!muted) }
                        CallControl("circle.grid.3x3.fill", "Keypad", active = false) { openKeypad(addCall = false) }
                        CallControl("speaker.wave.2.fill", "Speaker", active = speaker) {
                            CallRegistry.setSpeaker(!speaker)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        val other = CallRegistry.calls.firstOrNull { it.call !== call.call && it.state != Call.STATE_DISCONNECTED }
                        if (other != null) {
                            CallControl("arrow.triangle.merge", "Merge") { CallRegistry.merge(call.call, other.call) }
                        } else {
                            CallControl("person.badge.plus", "Add call", active = showContactPicker) {
                                showContactPicker = true
                            }
                        }
                        CallControl("pause.fill", "Hold", active = held) { CallRegistry.toggleHold(call.call) }
                        CallControl("record.circle", "Record", active = recording) { toggleRecording() }
                    }
                    Spacer(Modifier.height(22.dp))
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
    onDigit: (Char) -> Unit,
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
                    GlassSurface(
                        modifier = Modifier.size(54.dp),
                        shape = CircleShape,
                        emphasis = GlassEmphasis.Regular,
                        onClick = { onDigit(digit[0]) },
                    ) {
                        DialText(digit, style = IosTypography.title2, color = colors.content)
                    }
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
    val contacts by produceState<List<Contact>>(emptyList(), context) {
        value = withContext(Dispatchers.IO) {
            runCatching { ContactsRepository(context).loadAll() }.getOrDefault(emptyList())
        }
    }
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
    LaunchedEffect(Unit) {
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
