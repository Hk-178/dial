package com.hk.dial.data.calllog

import android.provider.CallLog

data class CallLogEntry(
    val id: Long,
    val number: String,
    val normalizedNumber: String,
    val name: String?,
    val photoUri: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
    val geocodedLocation: String?,
    val presentation: Int,
    val isRead: Boolean,
    val features: Int,
    /** Country of the SIM that handled the call, used to interpret [number]. */
    val countryIso: String = "",
    /** E.164 form of [number] (or exact digits when it cannot be converted). */
    val matchKey: String = "",
    val isNew: Boolean = false,
) {
    val isMissed: Boolean get() = isMissedCallType(type)
    val isOutgoing: Boolean get() = isOutgoingCallType(type)
    val isIncoming: Boolean get() = type == CallLog.Calls.INCOMING_TYPE
    val isVideo: Boolean get() = features and CallLog.Calls.FEATURES_VIDEO != 0
    val isWifi: Boolean get() = features and CallLog.Calls.FEATURES_WIFI != 0
    val isHd: Boolean get() = features and CallLog.Calls.FEATURES_HD_CALL != 0
}

data class CallGroup(
    val key: String,
    val number: String,
    val name: String?,
    val photoUri: String?,
    val type: Int,
    val date: Long,
    val duration: Long,
    val count: Int,
    val geocodedLocation: String?,
    val isVideo: Boolean,
    val isWifi: Boolean,
    val isHd: Boolean,
    val entryIds: List<Long>,
    val countryIso: String = "",
) {
    val isMissed: Boolean get() = isMissedCallType(type)
    val isOutgoing: Boolean get() = isOutgoingCallType(type)
}

fun isMissedCallType(type: Int): Boolean =
    type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE

fun isOutgoingCallType(type: Int): Boolean = type == CallLog.Calls.OUTGOING_TYPE
