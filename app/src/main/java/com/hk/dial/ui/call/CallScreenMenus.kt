package com.hk.dial.ui.call

import android.telecom.Call
import android.telecom.CallAudioState
import androidx.compose.foundation.background
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */

/** Builds the More menu actions for the current call and any background call. */
internal fun buildMoreMenuItems(
    call: TelecomCall,
    conference: Boolean,
    held: Boolean,
    backgroundCall: TelecomCall?,
    onAddCall: () -> Unit,
): List<CallMenuAction> = buildList {
    if (conference) {
        add(CallMenuAction("Add call", "person.badge.plus", onClick = onAddCall))
        if (backgroundCall != null) {
            if (call.call.details?.can(Call.Details.CAPABILITY_SWAP_CONFERENCE) == true) {
                add(CallMenuAction("Swap", "arrow.left.arrow.right") { CallRegistry.swapConference(call) })
            }
            if (call.call.details?.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) == true) {
                add(CallMenuAction("Merge", "arrow.triangle.merge") { CallRegistry.mergeConference(call) })
            }
        }
    } else if (backgroundCall != null) {
        val mergeable = CallRegistry.canMerge(call, backgroundCall)
        add(CallMenuAction("Merge", "arrow.triangle.merge", enabled = mergeable) {
            if (mergeable) CallRegistry.merge(call.call, backgroundCall.call)
        })
        add(CallMenuAction("Swap", "arrow.left.arrow.right") {
            if (backgroundCall.state == Call.STATE_RINGING) CallRegistry.answer(backgroundCall.call)
            else CallRegistry.toggleHold(backgroundCall.call)
        })
    } else {
        add(CallMenuAction("Add call", "person.badge.plus", onClick = onAddCall))
        add(
            CallMenuAction(
                label = if (held) "Resume" else "Hold",
                symbol = if (held) "play.fill" else "pause.fill",
            ) { CallRegistry.toggleHold(call.call) },
        )
    }
}

/** Builds the speaker/audio output menu actions. */
internal fun buildAudioMenuItems(): List<CallMenuAction> = buildList {
    val route = CallRegistry.audioRoute
    val mask = CallRegistry.supportedRoutes
    if ((mask and (CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_WIRED_HEADSET)) != 0) {
        add(
            CallMenuAction(
                label = "Wired or earpiece",
                symbol = "phone.fill",
                checked = route == CallAudioState.ROUTE_EARPIECE || route == CallAudioState.ROUTE_WIRED_HEADSET,
            ) { CallRegistry.requestAudioRoute(CallAudioState.ROUTE_WIRED_OR_EARPIECE) },
        )
    }
    if ((mask and CallAudioState.ROUTE_SPEAKER) != 0) {
        add(
            CallMenuAction("Speaker", "speaker.wave.2.fill", checked = route == CallAudioState.ROUTE_SPEAKER) {
                CallRegistry.requestAudioRoute(CallAudioState.ROUTE_SPEAKER)
            },
        )
    }
    if ((mask and CallAudioState.ROUTE_BLUETOOTH) != 0) {
        val devices = CallRegistry.bluetoothDevices
        if (devices.isEmpty()) {
            add(
                CallMenuAction("Bluetooth", "dot.radiowaves.left.and.right", checked = route == CallAudioState.ROUTE_BLUETOOTH) {
                    CallRegistry.requestAudioRoute(CallAudioState.ROUTE_BLUETOOTH)
                },
            )
        } else {
            devices.forEach { device ->
                val label = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Bluetooth"
                add(
                    CallMenuAction(
                        label = label,
                        symbol = "dot.radiowaves.left.and.right",
                        checked = route == CallAudioState.ROUTE_BLUETOOTH &&
                            CallRegistry.activeBluetoothDevice == device,
                    ) { CallRegistry.requestBluetooth(device) },
                )
            }
        }
    }
}
