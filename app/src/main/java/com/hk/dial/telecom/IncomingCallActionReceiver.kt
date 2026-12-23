package com.hk.dial.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.CallAudioState
import android.util.Log

/**
 * Broadcast actions for call notifications. Answer, call back and message are
 * activity intents handled by MainActivity; the rest act on a specific call here.
 */
class IncomingCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == CallNotifications.ACTION_MISSED_DISMISSED) {
            CallNotifications.removeMissed(
                context,
                intent.getStringExtra(CallNotifications.EXTRA_NUMBER).orEmpty(),
            )
            return
        }
        val callId = intent.getLongExtra(CallNotifications.EXTRA_CALL_ID, -1L)
        val target = CallRegistry.callById(callId)
        if (target == null) {
            Log.w(TAG, "Action ${intent.action} for unknown call $callId; asking Telecom")
            // The registry can be empty in a fresh process; Telecom still owns the call.
            if (intent.action == CallNotifications.ACTION_DECLINE || intent.action == CallNotifications.ACTION_HANGUP) {
                endCallViaTelecom(context)
            }
            CallNotifications.refresh(context)
            return
        }
        when (intent.action) {
            CallNotifications.ACTION_DECLINE ->
                if (!CallRegistry.decline(target.call)) endCallViaTelecom(context)
            CallNotifications.ACTION_HANGUP ->
                if (!CallRegistry.end(target.call)) endCallViaTelecom(context)
            CallNotifications.ACTION_MUTE -> CallRegistry.mute(!CallRegistry.muted)
            CallNotifications.ACTION_SPEAKER ->
                CallRegistry.setSpeaker(CallRegistry.audioRoute != CallAudioState.ROUTE_SPEAKER)
            else -> Log.w(TAG, "Unknown call action ${intent.action}")
        }
        CallNotifications.refresh(context)
    }

    private fun endCallViaTelecom(context: Context) {
        runCatching {
            (context.getSystemService(Context.TELECOM_SERVICE) as? android.telecom.TelecomManager)?.endCall()
        }.onFailure { Log.e(TAG, "Telecom endCall failed", it) }
    }

    private companion object {
        const val TAG = "DialCalls"
    }
}
