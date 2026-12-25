package com.hk.dial.ui.call

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaRecorder
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.PowerManager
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.ui.GlasmioButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val recordingLabel = call.name?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Unknown" }
    val recordingState = rememberCallRecording(context, recordingLabel, active)
    val recording = recordingState.recording
    var showRolePrompt by remember { mutableStateOf(false) }
    var speakerMenuOpen by remember { mutableStateOf(false) }
    var moreOpen by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val keypadTonesEnabled = remember {
        context.getSharedPreferences("dial_settings", Context.MODE_PRIVATE).getBoolean("keypad_tones", true)
    }
    val dtmf = remember { CallDtmfState(scope, call, newCallMode, keypadTonesEnabled) }
    dtmf.call = call
    dtmf.newCallMode = newCallMode
    dtmf.keypadTonesEnabled = keypadTonesEnabled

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
    val transitions = rememberCallTransitions(call, ringing, conference, gpuMode, backgroundCall, conferenceParticipants)
    CallScreenProximity(context, ringing, dialing, active, held, keypadOpen, showContactPicker, moreOpen, speakerMenuOpen)
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    fun requestDefaultDialer() {
        val manager = roleManager
        if (manager == null || runCatching { manager.isRoleHeld(RoleManager.ROLE_DIALER) }.getOrDefault(false)) return
        val intent = runCatching { manager.createRequestRoleIntent(RoleManager.ROLE_DIALER) }.getOrNull() ?: return
        roleLauncher.launch(intent)
    }

    DisposableEffect(Unit) {
        onDispose {
            DialTonePlayer.stop()
            if (!newCallMode) runCatching { CallRegistry.stopDtmf(call.call) }
        }
    }

    fun openKeypad(addCall: Boolean) {
        addCallOpen = addCall
        newCallMode = addCall
        keypadOpen = true
    }

    fun closeKeypad() {
        dtmf.cancel()
        keypadOpen = false
        addCallOpen = false
        showContactPicker = false
        newCallMode = false
        dtmf.entered = ""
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
    val moreItems = buildMoreMenuItems(
        call = call,
        conference = conference,
        held = held,
        backgroundCall = backgroundCall,
        onAddCall = { showContactPicker = true },
    )

    // Speaker menu lists every available output; it is only used when a
    // Bluetooth device exists, otherwise the Speaker button toggles directly.
    val bluetoothAvailable = CallRegistry.bluetoothDevices.isNotEmpty()
    val audioItems = buildAudioMenuItems()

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
                number = transitions.stableBackgroundNumber,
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
                showIncomingHeader = ringing || dialing || selectingAccount || transitions.answerMorph.value < 1f,
                answerProgress = transitions.answerMorph.value,
                incomingSlide = transitions.incomingSlide.value,
                conference = conference,
                conferenceProgress = transitions.conferenceMorph.value,
                participants = conferenceParticipants,
                fallbackParticipants = transitions.transitionParticipants,
                conferenceExpanded = transitions.conferenceExpanded,
                onToggleConference = { transitions.conferenceExpanded = !transitions.conferenceExpanded },
                nowMillis = nowMillis,
                ending = transitions.endingCallId == call.id,
                backgroundCall = transitions.transitionBackgroundCall,
                onSwapBackground = { other ->
                    if (other.state == Call.STATE_RINGING) CallRegistry.answer(other.call)
                    else CallRegistry.toggleHold(other.call)
                },
                muted = muted,
                recording = recording,
                recordEnabled = call.state == Call.STATE_ACTIVE,
                speakerActive = CallRegistry.audioRoute == CallAudioState.ROUTE_SPEAKER,
                showButtons = !keypadOpen,
                showControls = !ringing,
                onMute = { CallRegistry.mute(!muted) },
                onRecord = recordingState::toggle,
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
                    if (transitions.endingCallId != call.id) {
                        transitions.endingCallId = call.id
                        if (ringing && !transitions.answerCommitted) {
                            CallRegistry.decline(call.call)
                        } else {
                            recordingState.stop()
                            CallRegistry.end(call.call)
                        }
                        onDismiss()
                    }
                },
                onAnswer = { transitions.startAnswer(call, context, scope, gpuMode, ringing) },
            )
        }

        CallScreenOverlays(
            context = context,
            call = call,
            clipboard = clipboard,
            gpuMode = gpuMode,
            dtmf = dtmf,
            recordingState = recordingState,
            keypadOpen = keypadOpen,
            addCallOpen = addCallOpen,
            showContactPicker = showContactPicker,
            selectingAccount = selectingAccount,
            showRolePrompt = showRolePrompt,
            onAddNumber = ::addNumber,
            onCloseKeypad = ::closeKeypad,
            onOpenContactPicker = { showContactPicker = true },
            onContactPickerClose = { showContactPicker = false },
            onDismissRolePrompt = { showRolePrompt = false },
            onRequestDefaultDialer = ::requestDefaultDialer,
            onDismiss = onDismiss,
        )
    }
}
