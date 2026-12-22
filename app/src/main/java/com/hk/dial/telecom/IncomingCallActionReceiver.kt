package com.hk.dial.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.CallAudioState
import android.util.Log
import com.hk.dial.MainActivity

/** Notification actions for a call. Every intent carries the id of the call it belongs to. */
class IncomingCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val callId = intent.getLongExtra(CallNotifications.EXTRA_CALL_ID, -1L)
        val target = CallRegistry.callById(callId)
        if (target == null) {
            Log.w(TAG, "Action ${intent.action} for unknown call $callId")
            CallNotifications.refresh(context)
            return
        }
        when (intent.action) {
            CallNotifications.ACTION_ANSWER -> {
                CallRegistry.answer(target.call)
                try {
                    context.startActivity(
                        Intent(context, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    )
                } catch (t: Throwable) {
                    Log.e(TAG, "Could not open the in-call UI after answering", t)
                }
            }
            CallNotifications.ACTION_DECLINE -> CallRegistry.decline(target.call)
            CallNotifications.ACTION_HANGUP -> CallRegistry.end(target.call)
            CallNotifications.ACTION_MUTE -> CallRegistry.mute(!CallRegistry.muted)
            CallNotifications.ACTION_SPEAKER ->
                CallRegistry.setSpeaker(CallRegistry.audioRoute != CallAudioState.ROUTE_SPEAKER)
            else -> Log.w(TAG, "Unknown call action ${intent.action}")
        }
        CallNotifications.refresh(context)
    }

    private companion object {
        const val TAG = "DialCalls"
    }
}
