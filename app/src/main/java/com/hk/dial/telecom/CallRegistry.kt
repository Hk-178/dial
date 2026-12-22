package com.hk.dial.telecom

import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.VideoProfile
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** One live Telecom call, snapshotted for Compose and notifications. */
data class TelecomCall(
    val id: Long,
    val call: Call,
    val state: Int,
    val number: String,
    val name: String?,
    val photoUri: String?,
    val incoming: Boolean,
    val creationTime: Long,
    val connectedAt: Long?,
)

/**
 * Bridges [InCallService] call state into Compose, notifications and the
 * actions the in-call UI needs. Only populated while Dial holds the dialer role.
 */
object CallRegistry {
    private const val TAG = "DialCalls"

    var service by mutableStateOf<InCallService?>(null)
        private set
    var calls by mutableStateOf<List<TelecomCall>>(emptyList())
        private set
    var muted by mutableStateOf(false)
        private set
    var audioRoute by mutableStateOf(CallAudioState.ROUTE_EARPIECE)
        private set

    private val callbacks = mutableMapOf<Call, Call.Callback>()
    private val callIds = mutableMapOf<Call, Long>()
    private var nextCallId = 1L
    private val seenRinging = mutableSetOf<Call>()
    private val answeredCalls = mutableSetOf<Call>()
    private val missedNotified = mutableSetOf<Call>()
    private val connectTimes = mutableMapOf<Call, Long>()

    fun attach(service: InCallService) {
        this.service = service
        service.callAudioState?.let(::updateAudio)
    }

    fun detach() {
        callbacks.keys.toList().forEach { call ->
            callbacks.remove(call)?.let { callback ->
                try {
                    call.unregisterCallback(callback)
                } catch (t: Throwable) {
                    Log.e(TAG, "unregisterCallback failed", t)
                }
            }
        }
        calls = emptyList()
        callIds.clear()
        connectTimes.clear()
        seenRinging.clear()
        answeredCalls.clear()
        missedNotified.clear()
        service = null
    }

    fun callById(id: Long): TelecomCall? = calls.firstOrNull { it.id == id }

    fun add(call: Call) {
        if (callbacks.containsKey(call)) {
            update(call)
            return
        }
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = update(call)
            override fun onDetailsChanged(call: Call, details: Call.Details) = update(call)
            override fun onCallDestroyed(call: Call) = remove(call)
        }
        try {
            call.registerCallback(callback)
        } catch (t: Throwable) {
            Log.e(TAG, "registerCallback failed", t)
        }
        callbacks[call] = callback
        update(call)
    }

    fun remove(call: Call) {
        val snapshot = calls.firstOrNull { it.call === call }
        maybeShowMissed(call, snapshot)
        callbacks.remove(call)?.let { callback ->
            try {
                call.unregisterCallback(callback)
            } catch (t: Throwable) {
                Log.e(TAG, "unregisterCallback failed", t)
            }
        }
        calls = calls.filter { it.call !== call }
        callIds.remove(call)
        connectTimes.remove(call)
        seenRinging.remove(call)
        answeredCalls.remove(call)
        missedNotified.remove(call)
        refreshUi()
    }

    fun updateAudio(state: CallAudioState?) {
        if (state == null) return
        muted = state.isMuted
        audioRoute = state.route
        refreshUi()
    }

    fun mute(value: Boolean) {
        val svc = service ?: return
        try {
            svc.setMuted(value)
        } catch (t: Throwable) {
            Log.e(TAG, "setMuted($value) failed", t)
            return
        }
        muted = value
        refreshUi()
    }

    fun setSpeaker(enabled: Boolean) {
        val svc = service ?: return
        try {
            svc.setAudioRoute(if (enabled) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE)
        } catch (t: Throwable) {
            Log.e(TAG, "setAudioRoute failed", t)
        }
    }

    fun answer(call: Call) {
        answeredCalls += call
        try {
            call.answer(VideoProfile.STATE_AUDIO_ONLY)
        } catch (t: Throwable) {
            Log.e(TAG, "answer failed", t)
        }
    }

    fun decline(call: Call) {
        answeredCalls += call // handled by the user; don't classify as missed
        try {
            call.reject(false, null)
        } catch (t: Throwable) {
            Log.e(TAG, "reject failed", t)
        }
    }

    fun end(call: Call) {
        try {
            call.disconnect()
        } catch (t: Throwable) {
            Log.e(TAG, "disconnect failed", t)
        }
    }

    fun toggleHold(call: Call) {
        try {
            if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
        } catch (t: Throwable) {
            Log.e(TAG, "hold/unhold failed", t)
        }
    }

    fun playDtmf(call: Call, digit: Char) {
        try {
            call.playDtmfTone(digit)
        } catch (t: Throwable) {
            Log.e(TAG, "playDtmfTone failed", t)
        }
    }

    fun stopDtmf(call: Call) {
        try {
            call.stopDtmfTone()
        } catch (t: Throwable) {
            Log.e(TAG, "stopDtmfTone failed", t)
        }
    }

    fun merge(first: Call, second: Call) {
        try {
            first.conference(second)
        } catch (t: Throwable) {
            Log.e(TAG, "conference failed", t)
        }
    }

    private fun update(call: Call) {
        val details = call.details
        if (details == null) {
            Log.w(TAG, "Call details unavailable; keeping the last snapshot")
            refreshUi()
            return
        }
        val id = callIds.getOrPut(call) { nextCallId++ }
        val state = call.state
        val connectedAt = when {
            connectTimes.containsKey(call) -> connectTimes[call]
            state == Call.STATE_ACTIVE -> {
                val time = if (details.connectTimeMillis > 0) details.connectTimeMillis else System.currentTimeMillis()
                connectTimes[call] = time
                time
            }
            else -> null
        }
        val snapshot = TelecomCall(
            id = id,
            call = call,
            state = state,
            number = details.handle?.schemeSpecificPart.orEmpty(),
            name = details.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
                ?: details.callerDisplayName?.takeIf { it.isNotBlank() },
            photoUri = details.contactPhotoUri?.toString(),
            incoming = details.callDirection == Call.Details.DIRECTION_INCOMING,
            creationTime = details.creationTimeMillis,
            connectedAt = connectedAt,
        )
        calls = (calls.filter { it.call !== call } + snapshot).sortedBy { it.creationTime }
        if (snapshot.incoming && state == Call.STATE_RINGING) seenRinging += call
        if (state == Call.STATE_ACTIVE) answeredCalls += call
        maybeShowMissed(call, snapshot)
        refreshUi()
    }

    /** One missed-call notification per ringing call that ends without being answered. */
    private fun maybeShowMissed(call: Call, snapshot: TelecomCall?) {
        if (snapshot == null || !snapshot.incoming) return
        if (!seenRinging.contains(call) || answeredCalls.contains(call)) return
        val state = call.state
        if (state != Call.STATE_DISCONNECTED && state != Call.STATE_DISCONNECTING) return
        val cause = try {
            call.details?.disconnectCause?.code
        } catch (t: Throwable) {
            Log.e(TAG, "Could not read the disconnect cause", t)
            null
        }
        if (!isMissedDisconnectCause(cause)) {
            Log.i(TAG, "Not classifying as missed: disconnect cause $cause")
            return
        }
        val context = service?.applicationContext ?: return
        if (!missedNotified.add(call)) return
        CallNotifications.showMissed(context, snapshot.number, snapshot.name)
    }

    /**
     * A ringing incoming call that ends is only "missed" when the remote side gave up
     * (missed/canceled/busy) - not when it was rejected, blocked, pulled or answered elsewhere.
     */
    private fun isMissedDisconnectCause(code: Int?): Boolean = when (code) {
        null -> true
        DisconnectCause.REJECTED,
        DisconnectCause.ANSWERED_ELSEWHERE,
        DisconnectCause.CALL_PULLED,
        DisconnectCause.RESTRICTED,
        DisconnectCause.LOCAL,
        -> false
        else -> true
    }

    /**
     * Recomputes everything derived from the call list: the overlay and the
     * live-call notification (which is built from all remaining calls).
     */
    private fun refreshUi() {
        val context = service?.applicationContext ?: return
        if (calls.none { it.incoming && it.state == Call.STATE_RINGING }) {
            IncomingCallOverlay.dismiss(context)
        }
        CallNotifications.refresh(context)
    }
}
