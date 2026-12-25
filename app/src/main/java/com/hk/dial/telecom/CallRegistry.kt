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
    private const val TAG = "DialCalls"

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
    private val callIds = mutableMapOf<Call, Long>()
    private var nextCallId = 1L
    private val seenRinging = mutableSetOf<Call>()
    private val answeredCalls = mutableSetOf<Call>()
    private val missedNotified = mutableSetOf<Call>()
    private val connectTimes = mutableMapOf<Call, Long>()
    private val countryByAccount = mutableMapOf<PhoneAccountHandle?, String>()
    // Every call that ever joined the current conference, kept even after
    // Telecom detaches it, so End can still disconnect it.
    private val conferenceMembers = mutableSetOf<Call>()
    // Earliest connect time seen for a conference call (by conference Call).
    private val conferenceStart = mutableMapOf<Call, Long>()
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
        Log.i(TAG, "Drop: ${describe(call)}")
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

    /** Answers [call]; returns false when Telecom rejected the request. */
    fun answer(call: Call): Boolean = try {
        call.answer(VideoProfile.STATE_AUDIO_ONLY)
        answeredCalls += call
        true
    } catch (t: Throwable) {
        Log.e(TAG, "answer failed", t)
        false
    }

    /** Rejects [call]; returns false when Telecom rejected the request. */
    fun decline(call: Call): Boolean {
        answeredCalls += call // handled by the user; don't classify as missed
        return try {
            call.reject(false, null)
            true
        } catch (t: Throwable) {
            Log.e(TAG, "reject failed", t)
            false
        }
    }

    /**
     * Disconnects [call]. When it is (or was) part of a conference, every
     * remembered member still live is disconnected too - even one Telecom has
     * already detached - while unrelated held calls are left alone.
     * Returns false when Telecom rejected disconnecting [call] itself.
     */
    fun end(call: Call): Boolean {
        val inConference = conferenceMembers.contains(call) ||
            runCatching {
                call.parent != null ||
                    call.children.isNotEmpty() ||
                    call.details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true
            }.getOrDefault(false)
        val targets = linkedSetOf<Call>()
        targets += call
        if (inConference) {
            conferenceMembers.filterTo(targets) { it.isLive() }
            runCatching { call.parent }.getOrNull()?.let { if (it.isLive()) targets += it }
            runCatching { call.children }.getOrNull()?.forEach { if (it.isLive()) targets += it }
        }
        Log.i(TAG, "End: ${describe(call)} conference=$inConference targets=${targets.map { describe(it) }}")
        var primaryOk = false
        targets.forEach { target ->
            try {
                target.disconnect()
                if (target === call) primaryOk = true
            } catch (t: Throwable) {
                Log.e(TAG, "disconnect failed for ${describe(target)}", t)
            }
        }
        return primaryOk
    }

    private fun Call.isLive(): Boolean =
        state != Call.STATE_DISCONNECTED && state != Call.STATE_DISCONNECTING

    /** Compact call identity for the conference/End logs. */
    private fun describe(call: Call): String {
        val details = runCatching { call.details }.getOrNull()
        val parent = runCatching { call.parent }.getOrNull()
        val children = runCatching { call.children }.getOrNull().orEmpty()
        val cause = details?.disconnectCause
        return buildString {
            append("call#").append(callIds[call] ?: -1)
            append(" state=").append(stateName(call.state))
            append(" parent=").append(parent?.let { callIds[it] ?: -1 } ?: "none")
            append(" children=").append(children.map { callIds[it] ?: -1 })
            append(" conference=").append(details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true)
            if (cause != null) append(" cause=").append(cause.code).append('/').append(cause.label)
        }
    }

    private fun stateName(state: Int): String = when (state) {
        Call.STATE_NEW -> "NEW"
        Call.STATE_DIALING -> "DIALING"
        Call.STATE_RINGING -> "RINGING"
        Call.STATE_HOLDING -> "HOLDING"
        Call.STATE_ACTIVE -> "ACTIVE"
        Call.STATE_DISCONNECTED -> "DISCONNECTED"
        Call.STATE_CONNECTING -> "CONNECTING"
        Call.STATE_DISCONNECTING -> "DISCONNECTING"
        Call.STATE_SELECT_PHONE_ACCOUNT -> "SELECT_ACCOUNT"
        Call.STATE_AUDIO_PROCESSING -> "AUDIO_PROCESSING"
        else -> state.toString()
    }

    fun selectPhoneAccount(call: TelecomCall, account: PhoneAccountHandle) {
        try {
            call.call.phoneAccountSelected(account, false)
        } catch (t: Throwable) {
            Log.e(TAG, "phoneAccountSelected failed", t)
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
        // Both sides are remembered before Telecom merges them, so a later End
        // reaches them even if the conference is torn down and they detach.
        conferenceMembers += first
        conferenceMembers += second
        Log.i(TAG, "Merge: first[${describe(first)}] second[${describe(second)}]")
        try {
            first.conference(second)
        } catch (t: Throwable) {
            Log.e(TAG, "conference failed", t)
        }
    }

    /** The call the in-call surface should show: ringing, dialing, active, then held. */
    fun displayedCall(): TelecomCall? =
        calls.filter { it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING }
            .minWithOrNull(
                compareBy<TelecomCall> { displayPriority(it) }
                    .thenBy { if (it.isConference) 0 else if (it.parentId != null) 2 else 1 }
                    .thenBy { it.creationTime },
            )

    private fun displayPriority(call: TelecomCall): Int = when {
        call.state == Call.STATE_RINGING -> 0
        call.state == Call.STATE_DIALING ||
            call.state == Call.STATE_CONNECTING ||
            call.state == Call.STATE_SELECT_PHONE_ACCOUNT -> 1
        call.state == Call.STATE_ACTIVE -> 2
        call.state == Call.STATE_HOLDING -> 3
        else -> 4
    }

    /** Merge is only offered once the second call is answered and Telecom allows it. */
    fun canMerge(first: TelecomCall, second: TelecomCall): Boolean {
        val firstAnswered = first.state == Call.STATE_ACTIVE || first.state == Call.STATE_HOLDING
        val secondAnswered = second.state == Call.STATE_ACTIVE || second.state == Call.STATE_HOLDING
        if (!firstAnswered || !secondAnswered) return false
        if (first.state != Call.STATE_ACTIVE && second.state != Call.STATE_ACTIVE) return false
        if (second.connectedAt == null) return false
        val conferenceable = runCatching { first.call.conferenceableCalls }.getOrNull().orEmpty()
        if (conferenceable.any { it === second.call }) return true
        return first.call.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true
    }

    fun conferenceChildren(call: TelecomCall): List<TelecomCall> {
        val children = runCatching { call.call.children }.getOrNull().orEmpty()
        return children.mapNotNull { child -> calls.firstOrNull { it.call === child } }
            .sortedBy { it.creationTime }
    }

    /** Earliest connect time across a conference and its known members. */
    fun conferenceConnectedAt(call: TelecomCall): Long? {
        val candidates = mutableListOf<Long>()
        call.connectedAt?.let { candidates += it }
        conferenceStart[call.call]?.let { candidates += it }
        if (call.isConference) {
            conferenceChildren(call).forEach { child ->
                child.connectedAt?.let { candidates += it }
                conferenceStart[child.call]?.let { candidates += it }
            }
        }
        val parent = runCatching { call.call.parent }.getOrNull()
        if (parent != null) {
            conferenceStart[parent]?.let { candidates += it }
            calls.firstOrNull { it.call === parent }?.connectedAt?.let { candidates += it }
        }
        return candidates.minOrNull()
    }

    fun canDropFromConference(call: TelecomCall): Boolean =
        call.call.details?.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE) == true

    fun canSeparateFromConference(call: TelecomCall): Boolean =
        call.call.details?.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE) == true

    fun dropFromConference(call: TelecomCall) = end(call.call)

    fun separateFromConference(call: TelecomCall) {
        try {
            call.call.splitFromConference()
        } catch (t: Throwable) {
            Log.e(TAG, "splitFromConference failed", t)
        }
    }

    fun mergeConference(call: TelecomCall) {
        try {
            call.call.mergeConference()
        } catch (t: Throwable) {
            Log.e(TAG, "mergeConference failed", t)
        }
    }

    fun swapConference(call: TelecomCall) {
        try {
            call.call.swapConference()
        } catch (t: Throwable) {
            Log.e(TAG, "swapConference failed", t)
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
            Log.i(TAG, "Disconnecting: ${describe(call)}")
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
}
