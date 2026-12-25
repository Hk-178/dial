package com.hk.dial.telecom

import android.bluetooth.BluetoothDevice
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import android.util.Log
import com.hk.dial.data.blocking.BlockedNumberStore
import com.hk.dial.util.phoneCountryIso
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
    /** Country of the SIM that handled the call, used to interpret [number]. */
    val countryIso: String = "",
    /** Whether the call is carried over Wi-Fi (shows the VoWiFi badge). */
    val isWifi: Boolean = false,
    /** Whether Telecom reports this call as a conference (the parent). */
    val isConference: Boolean = false,
    val parentId: Long? = null,
    val childIds: List<Long> = emptyList(),
)

/**
 * Bridges [InCallService] call state into Compose, notifications and the
 * actions the in-call UI needs. Only populated while Dial holds the dialer role.
 */
object CallRegistry {
    internal const val TAG = "DialCalls"

    var service by mutableStateOf<InCallService?>(null)
        private set
    var calls by mutableStateOf<List<TelecomCall>>(emptyList())
        private set
    var muted by mutableStateOf(false)
        private set
    var audioRoute by mutableStateOf(CallAudioState.ROUTE_EARPIECE)
        private set
    var supportedRoutes by mutableStateOf(0)
        private set
    var bluetoothDevices by mutableStateOf<List<BluetoothDevice>>(emptyList())
        private set
    var activeBluetoothDevice by mutableStateOf<BluetoothDevice?>(null)
        private set

    private val callbacks = mutableMapOf<Call, Call.Callback>()
    internal val callIds = mutableMapOf<Call, Long>()
    private var nextCallId = 1L
    private val seenRinging = mutableSetOf<Call>()
    internal val answeredCalls = mutableSetOf<Call>()
    private val missedNotified = mutableSetOf<Call>()
    private val connectTimes = mutableMapOf<Call, Long>()
    private val countryByAccount = mutableMapOf<PhoneAccountHandle?, String>()
    // Every call that ever joined the current conference, kept even after
    // Telecom detaches it, so End can still disconnect it.
    internal val conferenceMembers = mutableSetOf<Call>()
    // Earliest connect time seen for a conference call (by conference Call).
    internal val conferenceStart = mutableMapOf<Call, Long>()
    private val disconnectedLogged = mutableSetOf<Call>()
    // Ringing calls already checked against the block list.
    private val blockedRejected = mutableSetOf<Call>()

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
        countryByAccount.clear()
        supportedRoutes = 0
        bluetoothDevices = emptyList()
        activeBluetoothDevice = null
        seenRinging.clear()
        answeredCalls.clear()
        missedNotified.clear()
        conferenceMembers.clear()
        disconnectedLogged.clear()
        blockedRejected.clear()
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
        Log.i(TAG, "Drop: ${describeCall(call)}")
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
        conferenceStart.remove(call)
        seenRinging.remove(call)
        answeredCalls.remove(call)
        missedNotified.remove(call)
        disconnectedLogged.remove(call)
        blockedRejected.remove(call)
        // A disconnected member no longer needs to be remembered; live ones stay.
        conferenceMembers.removeAll { member ->
            member.state == Call.STATE_DISCONNECTED && calls.none { it.call === member }
        }
        refreshUi()
    }

    fun updateAudio(state: CallAudioState?) {
        if (state == null) return
        muted = state.isMuted
        audioRoute = state.route
        supportedRoutes = state.supportedRouteMask
        bluetoothDevices = runCatching { state.supportedBluetoothDevices.toList() }.getOrDefault(emptyList())
        activeBluetoothDevice = runCatching { state.activeBluetoothDevice }.getOrNull()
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
        requestAudioRoute(if (enabled) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_WIRED_OR_EARPIECE)
    }

    fun requestAudioRoute(route: Int) {
        val svc = service ?: return
        try {
            svc.setAudioRoute(route)
        } catch (t: Throwable) {
            Log.e(TAG, "setAudioRoute($route) failed", t)
        }
    }

    fun requestBluetooth(device: BluetoothDevice) {
        val svc = service ?: return
        try {
            svc.requestBluetoothAudio(device)
        } catch (t: Throwable) {
            Log.e(TAG, "requestBluetoothAudio failed", t)
        }
    }



    private fun countryFor(account: PhoneAccountHandle?): String {
        val context = service?.applicationContext ?: return ""
        return countryByAccount.getOrPut(account) { phoneCountryIso(context, account) }
    }

    private fun update(call: Call) {
        val details = call.details
        if (details == null) {
            Log.w(TAG, "Call details unavailable; keeping the last snapshot")
            refreshUi()
            return
        }
        // A blocked caller never rings in Dial: reject before a snapshot or
        // notification exists so nothing flashes on screen.
        if (call.state == Call.STATE_RINGING &&
            details.callDirection == Call.Details.DIRECTION_INCOMING &&
            blockedRejected.add(call)
        ) {
            val context = service?.applicationContext
            val number = details.handle?.schemeSpecificPart.orEmpty()
            if (context != null && BlockedNumberStore.isBlocked(context, number)) {
                Log.i(TAG, "Rejecting blocked call from $number")
                runCatching { call.reject(false, null) }
                    .onFailure { Log.e(TAG, "Could not reject blocked call", it) }
                refreshUi()
                return
            }
        }
        val id = callIds.getOrPut(call) { nextCallId++ }
        val state = call.state
        val connectedAt = when {
            connectTimes.containsKey(call) -> connectTimes[call]
            details.connectTimeMillis > 0 -> details.connectTimeMillis.also { connectTimes[call] = it }
            state == Call.STATE_ACTIVE -> System.currentTimeMillis().also { connectTimes[call] = it }
            else -> null
        }
        val parent = runCatching { call.parent }.getOrNull()
        val children = runCatching { call.children }.getOrNull().orEmpty()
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
            countryIso = countryFor(details.accountHandle),
            isWifi = details.hasProperty(Call.Details.PROPERTY_WIFI),
            isConference = details.hasProperty(Call.Details.PROPERTY_CONFERENCE),
            parentId = parent?.let { callIds.getOrPut(it) { nextCallId++ } },
            childIds = children.map { callIds.getOrPut(it) { nextCallId++ } },
        )
        calls = (calls.filter { it.call !== call } + snapshot).sortedBy { it.creationTime }
        // Remember everyone attached to a conference so End can reach them later.
        if (parent != null || children.isNotEmpty()) {
            conferenceMembers += call
            if (parent != null) conferenceMembers += parent
            conferenceMembers += children
        }
        if (snapshot.incoming && state == Call.STATE_RINGING) seenRinging += call
        if (state == Call.STATE_ACTIVE) answeredCalls += call
        if (connectedAt != null) {
            val parentCall = parent
            val confKey = when {
                snapshot.isConference -> call
                parentCall != null -> parentCall
                children.isNotEmpty() -> call
                else -> null
            }
            if (confKey != null) {
                val prev = conferenceStart[confKey]
                if (prev == null || connectedAt < prev) conferenceStart[confKey] = connectedAt
            }
        }
        if ((state == Call.STATE_DISCONNECTED || state == Call.STATE_DISCONNECTING) && disconnectedLogged.add(call)) {
            Log.i(TAG, "Disconnecting: ${describeCall(call)}")
        }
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

    fun answer(call: Call): Boolean = doAnswer(call)
    fun decline(call: Call): Boolean = doDecline(call)
    fun end(call: Call): Boolean = doEnd(call)
    fun selectPhoneAccount(call: TelecomCall, account: PhoneAccountHandle) = doSelectPhoneAccount(call, account)
    fun toggleHold(call: Call) = doToggleHold(call)
    fun playDtmf(call: Call, digit: Char) = doPlayDtmf(call, digit)
    fun stopDtmf(call: Call) = doStopDtmf(call)
    fun merge(first: Call, second: Call) = doMerge(first, second)

    /** The call the in-call surface should show: ringing, dialing, active, then held. */
    fun displayedCall(): TelecomCall? = doDisplayedCall()

    /** Merge is only offered once the second call is answered and Telecom allows it. */
    fun canMerge(first: TelecomCall, second: TelecomCall): Boolean = doCanMerge(first, second)
    fun conferenceChildren(call: TelecomCall): List<TelecomCall> = doConferenceChildren(call)
    /** Earliest connect time across a conference and its known members. */
    fun conferenceConnectedAt(call: TelecomCall): Long? = doConferenceConnectedAt(call)
    fun canDropFromConference(call: TelecomCall): Boolean = doCanDropFromConference(call)
    fun canSeparateFromConference(call: TelecomCall): Boolean = doCanSeparateFromConference(call)
    fun dropFromConference(call: TelecomCall) = doDropFromConference(call)
    fun separateFromConference(call: TelecomCall) = doSeparateFromConference(call)
    fun mergeConference(call: TelecomCall) = doMergeConference(call)
    fun swapConference(call: TelecomCall) = doSwapConference(call)
}
