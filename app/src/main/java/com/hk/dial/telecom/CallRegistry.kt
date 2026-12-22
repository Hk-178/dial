package com.hk.dial.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One live Telecom call, snapshotted for Compose. */
data class TelecomCall(
    val call: Call,
    val state: Int,
    val number: String,
    val name: String?,
    val photoUri: String?,
    val incoming: Boolean,
    val creationTime: Long,
)

/**
 * Bridges [InCallService] call state into Compose and exposes the actions the
 * in-call UI needs. Only populated while Dial holds the dialer role.
 */
object CallRegistry {
    var service by mutableStateOf<InCallService?>(null)
        private set
    var calls by mutableStateOf<List<TelecomCall>>(emptyList())
        private set
    var muted by mutableStateOf(false)
        private set
    var audioRoute by mutableStateOf(CallAudioState.ROUTE_EARPIECE)
        private set

    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private val seenRinging = mutableSetOf<Call>()
    private val answeredCalls = mutableSetOf<Call>()
    private val missedNotified = mutableSetOf<Call>()

    fun attach(service: InCallService) {
        this.service = service
        service.callAudioState?.let(::updateAudio)
    }

    fun detach() {
        callbacks.keys.toList().forEach { call ->
            callbacks.remove(call)?.let { callback -> runCatching { call.unregisterCallback(callback) } }
        }
        calls = emptyList()
        service = null
    }

    fun add(call: Call) {
        if (callbacks.containsKey(call)) {
            update(call)
            return
        }
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = update(call)
            override fun onDetailsChanged(call: Call, details: Call.Details) = update(call)

            override fun onCallDestroyed(call: Call) {
                service?.applicationContext?.let(IncomingCallNotification::dismiss)
                update(call)
            }
        }
        runCatching { call.registerCallback(callback) }
        callbacks[call] = callback
        update(call)
    }

    fun remove(call: Call) {
        callbacks.remove(call)?.let { callback -> runCatching { call.unregisterCallback(callback) } }
        calls = calls.filter { it.call !== call }
    }

    fun updateAudio(state: CallAudioState?) {
        if (state == null) return
        muted = state.isMuted
        audioRoute = state.route
    }

    fun mute(value: Boolean) {
        service?.setMuted(value)
        muted = value
    }

    fun setSpeaker(enabled: Boolean) {
        service?.setAudioRoute(if (enabled) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
    }

    fun answer(call: Call) {
        answeredCalls += call
        runCatching { call.answer(VideoProfile.STATE_AUDIO_ONLY) }
    }

    fun decline(call: Call) {
        answeredCalls += call // handled by user; don't classify as missed
        runCatching { call.reject(false, null) }
    }

    fun end(call: Call) {
        runCatching { call.disconnect() }
    }

    fun toggleHold(call: Call) {
        runCatching { if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold() }
    }

    fun playDtmf(call: Call, digit: Char) = runCatching { call.playDtmfTone(digit) }

    fun stopDtmf(call: Call) = runCatching { call.stopDtmfTone() }

    fun merge(first: Call, second: Call) = runCatching { first.conference(second) }

    private fun update(call: Call) {
        val details = call.details ?: return
        val number = details.handle?.schemeSpecificPart.orEmpty()
        val snapshot = TelecomCall(
            call = call,
            state = call.state,
            number = number,
            name = details.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
                ?: details.callerDisplayName?.takeIf { it.isNotBlank() },
            photoUri = details.contactPhotoUri?.toString(),
            incoming = details.callDirection == Call.Details.DIRECTION_INCOMING,
            creationTime = details.creationTimeMillis,
        )
        calls = (calls.filter { it.call !== call } + snapshot).sortedBy { it.creationTime }
        if (snapshot.incoming && snapshot.state == Call.STATE_RINGING) seenRinging += call
        if (snapshot.state == Call.STATE_ACTIVE) answeredCalls += call

        val hasRingingIncoming = calls.any { it.incoming && it.state == Call.STATE_RINGING }
        val active = calls.firstOrNull { it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING || it.state == Call.STATE_HOLDING }
        val ctx = service?.applicationContext
        if (!hasRingingIncoming) {
            ctx?.let {
                IncomingCallOverlay.dismiss(it)
                if (active != null) {
                    IncomingCallNotification.showOngoing(it, active.number, active.name)
                } else {
                    // if a ringing incoming call ended without being answered, show missed
                    val missed = snapshot.incoming && seenRinging.contains(call) && !answeredCalls.contains(call) &&
                        (snapshot.state == Call.STATE_DISCONNECTED || snapshot.state == Call.STATE_DISCONNECTING)
                    if (missed && missedNotified.add(call)) {
                        IncomingCallNotification.showMissed(it, snapshot.number, snapshot.name)
                    } else if (!missed) {
                        IncomingCallNotification.dismiss(it)
                    }
                }
            }
        }
    }
}
