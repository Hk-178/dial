package com.hk.dial.telecom

import android.bluetooth.BluetoothDevice
import android.telecom.Call
import android.telecom.PhoneAccountHandle
import android.telecom.VideoProfile
import android.util.Log

/** Call control actions, conference queries and diagnostic logging for [CallRegistry]. */
    /** Answers [call]; returns false when Telecom rejected the request. */
internal fun CallRegistry.doAnswer(call: Call): Boolean = try {
        call.answer(VideoProfile.STATE_AUDIO_ONLY)
        answeredCalls += call
        true
    } catch (t: Throwable) {
        Log.e(TAG, "answer failed", t)
        false
    }

    /** Rejects [call]; returns false when Telecom rejected the request. */
internal fun CallRegistry.doDecline(call: Call): Boolean {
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
private fun Call.isLive(): Boolean =
    state != Call.STATE_DISCONNECTED && state != Call.STATE_DISCONNECTING

internal fun CallRegistry.doEnd(call: Call): Boolean {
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
        Log.i(TAG, "End: ${describeCall(call)} conference=$inConference targets=${targets.map { describeCall(it) }}")
        var primaryOk = false
        targets.forEach { target ->
            try {
                target.disconnect()
                if (target === call) primaryOk = true
            } catch (t: Throwable) {
                Log.e(TAG, "disconnect failed for ${describeCall(target)}", t)
            }
        }
        return primaryOk
    }

    /** Compact call identity for the conference/End logs. */
internal fun CallRegistry.describeCall(call: Call): String {
        val details = runCatching { call.details }.getOrNull()
        val parent = runCatching { call.parent }.getOrNull()
        val children = runCatching { call.children }.getOrNull().orEmpty()
        val cause = details?.disconnectCause
        return buildString {
            append("call#").append(callIds[call] ?: -1)
            append(" state=").append(callStateName(call.state))
            append(" parent=").append(parent?.let { callIds[it] ?: -1 } ?: "none")
            append(" children=").append(children.map { callIds[it] ?: -1 })
            append(" conference=").append(details?.hasProperty(Call.Details.PROPERTY_CONFERENCE) == true)
            if (cause != null) append(" cause=").append(cause.code).append('/').append(cause.label)
        }
    }

internal fun CallRegistry.callStateName(state: Int): String = when (state) {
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

internal fun CallRegistry.doSelectPhoneAccount(call: TelecomCall, account: PhoneAccountHandle) {
        try {
            call.call.phoneAccountSelected(account, false)
        } catch (t: Throwable) {
            Log.e(TAG, "phoneAccountSelected failed", t)
        }
    }

internal fun CallRegistry.doToggleHold(call: Call) {
        try {
            if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
        } catch (t: Throwable) {
            Log.e(TAG, "hold/unhold failed", t)
        }
    }

internal fun CallRegistry.doPlayDtmf(call: Call, digit: Char) {
        try {
            call.playDtmfTone(digit)
        } catch (t: Throwable) {
            Log.e(TAG, "playDtmfTone failed", t)
        }
    }

internal fun CallRegistry.doStopDtmf(call: Call) {
        try {
            call.stopDtmfTone()
        } catch (t: Throwable) {
            Log.e(TAG, "stopDtmfTone failed", t)
        }
    }

internal fun CallRegistry.doMerge(first: Call, second: Call) {
        // Both sides are remembered before Telecom merges them, so a later End
        // reaches them even if the conference is torn down and they detach.
        conferenceMembers += first
        conferenceMembers += second
        Log.i(TAG, "Merge: first[${describeCall(first)}] second[${describeCall(second)}]")
        try {
            first.conference(second)
        } catch (t: Throwable) {
            Log.e(TAG, "conference failed", t)
        }
    }

    /** The call the in-call surface should show: ringing, dialing, active, then held. */
internal fun CallRegistry.doDisplayedCall(): TelecomCall? =
        calls.filter { it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING }
            .minWithOrNull(
                compareBy<TelecomCall> { displayPriorityOf(it) }
                    .thenBy { if (it.isConference) 0 else if (it.parentId != null) 2 else 1 }
                    .thenBy { it.creationTime },
            )

internal fun CallRegistry.displayPriorityOf(call: TelecomCall): Int = when {
        call.state == Call.STATE_RINGING -> 0
        call.state == Call.STATE_DIALING ||
            call.state == Call.STATE_CONNECTING ||
            call.state == Call.STATE_SELECT_PHONE_ACCOUNT -> 1
        call.state == Call.STATE_ACTIVE -> 2
        call.state == Call.STATE_HOLDING -> 3
        else -> 4
    }

    /** Merge is only offered once the second call is answered and Telecom allows it. */
internal fun CallRegistry.doCanMerge(first: TelecomCall, second: TelecomCall): Boolean {
        val firstAnswered = first.state == Call.STATE_ACTIVE || first.state == Call.STATE_HOLDING
        val secondAnswered = second.state == Call.STATE_ACTIVE || second.state == Call.STATE_HOLDING
        if (!firstAnswered || !secondAnswered) return false
        if (first.state != Call.STATE_ACTIVE && second.state != Call.STATE_ACTIVE) return false
        if (second.connectedAt == null) return false
        val conferenceable = runCatching { first.call.conferenceableCalls }.getOrNull().orEmpty()
        if (conferenceable.any { it === second.call }) return true
        return first.call.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true
    }

internal fun CallRegistry.doConferenceChildren(call: TelecomCall): List<TelecomCall> {
        val children = runCatching { call.call.children }.getOrNull().orEmpty()
        return children.mapNotNull { child -> calls.firstOrNull { it.call === child } }
            .sortedBy { it.creationTime }
    }

    /** Earliest connect time across a conference and its known members. */
internal fun CallRegistry.doConferenceConnectedAt(call: TelecomCall): Long? {
        val candidates = mutableListOf<Long>()
        call.connectedAt?.let { candidates += it }
        conferenceStart[call.call]?.let { candidates += it }
        if (call.isConference) {
            doConferenceChildren(call).forEach { child ->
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

internal fun CallRegistry.doCanDropFromConference(call: TelecomCall): Boolean =
        call.call.details?.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE) == true

internal fun CallRegistry.doCanSeparateFromConference(call: TelecomCall): Boolean =
        call.call.details?.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE) == true

internal fun CallRegistry.doDropFromConference(call: TelecomCall) = doEnd(call.call)

internal fun CallRegistry.doSeparateFromConference(call: TelecomCall) {
        try {
            call.call.splitFromConference()
        } catch (t: Throwable) {
            Log.e(TAG, "splitFromConference failed", t)
        }
    }

internal fun CallRegistry.doMergeConference(call: TelecomCall) {
        try {
            call.call.mergeConference()
        } catch (t: Throwable) {
            Log.e(TAG, "mergeConference failed", t)
        }
    }

internal fun CallRegistry.doSwapConference(call: TelecomCall) {
        try {
            call.call.swapConference()
        } catch (t: Throwable) {
            Log.e(TAG, "swapConference failed", t)
        }
    }
