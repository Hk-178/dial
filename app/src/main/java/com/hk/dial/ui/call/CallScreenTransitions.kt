package com.hk.dial.ui.call

import android.content.Context
import android.os.PowerManager
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.ui.scale.GpuMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Morph, answer, and snapshot state that survives Telecom call transitions. */
internal class CallTransitionState(
    val answerMorph: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    val conferenceMorph: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    val incomingSlide: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>,
    initialNumber: String,
    initialBackgroundCall: TelecomCall?,
    initialParticipants: List<TelecomCall>,
    initiallyAnswered: Boolean,
) {
    // 0 = incoming two-button layout, 1 = merged End pill / ongoing layout.
    var answerCommitted by mutableStateOf(initiallyAnswered)
    // Set while a decline/end is in flight for a specific call, so a fast
    // second tap can neither answer a call being rejected nor end one being answered.
    var endingCallId by mutableStateOf<Long?>(null)
    // 0 = normal call header + on-hold bar, 1 = single "Conference call" title.
    var conferenceExpanded by mutableStateOf(false)
    var stableBackgroundNumber by mutableStateOf(initialNumber)
    var transitionBackgroundCall by mutableStateOf(initialBackgroundCall)
    var transitionParticipants by mutableStateOf(initialParticipants)

    fun startAnswer(
        call: TelecomCall,
        context: Context,
        scope: CoroutineScope,
        gpuMode: GpuMode,
        ringing: Boolean,
    ) {
        if (answerCommitted || endingCallId == call.id || !ringing) return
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
}

@Composable
internal fun rememberCallTransitions(
    call: TelecomCall,
    ringing: Boolean,
    conference: Boolean,
    gpuMode: GpuMode,
    backgroundCall: TelecomCall?,
    conferenceParticipants: List<TelecomCall>,
): CallTransitionState {
    val state = remember {
        CallTransitionState(
            answerMorph = Animatable(if (ringing) 0f else 1f),
            conferenceMorph = Animatable(if (conference) 1f else 0f),
            incomingSlide = Animatable(1f),
            initialNumber = call.number,
            initialBackgroundCall = backgroundCall,
            initialParticipants = conferenceParticipants,
            initiallyAnswered = !ringing,
        )
    }
    LaunchedEffect(ringing, call.number) { if (ringing) state.stableBackgroundNumber = call.number }
    LaunchedEffect(ringing) {
        if (ringing) {
            state.incomingSlide.snapTo(0f)
            if (gpuMode.minimalAnimations) state.incomingSlide.snapTo(1f)
            else state.incomingSlide.animateTo(1f, morphSpec(gpuMode))
        } else {
            state.incomingSlide.snapTo(1f)
        }
    }
    LaunchedEffect(backgroundCall, conference) {
        // Keep the last caller only during a conference transition; a waiting
        // call that ends unanswered must clear the bar, not stay as "Swap".
        if (backgroundCall != null) state.transitionBackgroundCall = backgroundCall
        else if (!conference) state.transitionBackgroundCall = null
    }
    LaunchedEffect(conferenceParticipants) {
        if (conferenceParticipants.isNotEmpty()) state.transitionParticipants = conferenceParticipants
    }
    LaunchedEffect(ringing) {
        if (ringing) {
            state.answerCommitted = false
            state.answerMorph.snapTo(0f)
        } else if (state.answerMorph.value < 1f) {
            // The call is no longer ringing - it may have been answered from the
            // overlay or the notification - so always finish the merge. Otherwise
            // the incoming layout would stay on screen with a dead Answer button.
            state.answerCommitted = true
            if (gpuMode.minimalAnimations) state.answerMorph.snapTo(1f)
            else state.answerMorph.animateTo(1f, morphSpec(gpuMode))
        }
    }
    // Answering can be silently ignored (e.g. the call was already gone). If the
    // call is still ringing a few seconds later, undo the merge.
    LaunchedEffect(state.answerCommitted, ringing) {
        if (!state.answerCommitted || !ringing) return@LaunchedEffect
        delay(4000)
        if (state.answerCommitted && ringing) {
            state.answerCommitted = false
            state.answerMorph.animateTo(0f, morphSpec(gpuMode))
        }
    }
    // A decline/end that never lands would otherwise leave the buttons dead.
    LaunchedEffect(state.endingCallId) {
        val endingId = state.endingCallId ?: return@LaunchedEffect
        delay(3000)
        if (state.endingCallId == endingId) state.endingCallId = null
    }
    LaunchedEffect(conference) {
        val target = if (conference) 1f else 0f
        if (gpuMode.minimalAnimations) {
            state.conferenceMorph.snapTo(target)
        } else {
            state.conferenceMorph.animateTo(target, morphSpec(gpuMode))
        }
        state.stableBackgroundNumber = call.number
        if (!conference) {
            state.conferenceExpanded = false
            state.transitionBackgroundCall = null
            state.transitionParticipants = emptyList()
        }
    }
    return state
}

/** Proximity screen-off only while talking on the earpiece with no picker covering the screen. */
@Composable
internal fun CallScreenProximity(
    context: Context,
    ringing: Boolean,
    dialing: Boolean,
    active: Boolean,
    held: Boolean,
    keypadOpen: Boolean,
    showContactPicker: Boolean,
    moreOpen: Boolean,
    speakerMenuOpen: Boolean,
) {
    // Speaker, wired headset and Bluetooth leave the screen alone; the lock is
    // always released on route change and dispose.
    val proximityWakeLock = remember {
        val power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        runCatching {
            power?.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "Dial:proximity")
                ?.apply { setReferenceCounted(false) }
        }.getOrNull()
    }
    val proximityActive = !ringing && !dialing && !keypadOpen && !showContactPicker &&
        !moreOpen && !speakerMenuOpen &&
        (active || held) && CallRegistry.audioRoute == android.telecom.CallAudioState.ROUTE_EARPIECE
    DisposableEffect(proximityActive) {
        if (proximityActive) runCatching { proximityWakeLock?.acquire() }
        onDispose {
            runCatching { if (proximityWakeLock?.isHeld == true) proximityWakeLock.release() }
        }
    }
}
