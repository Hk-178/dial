package com.hk.dial.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.Call
import com.hk.dial.MainActivity

/** Notification actions for a ringing call. */
class IncomingCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ringing = CallRegistry.calls.firstOrNull { it.incoming && it.state == Call.STATE_RINGING }?.call
        val active = CallRegistry.calls.firstOrNull { it.state == Call.STATE_ACTIVE || it.state == Call.STATE_DIALING || it.state == Call.STATE_CONNECTING || it.state == Call.STATE_HOLDING }?.call
        val call = ringing ?: active ?: return
        when (intent.action) {
            IncomingCallNotification.ACTION_ANSWER -> {
                CallRegistry.answer(call)
                IncomingCallNotification.dismiss(context)
                runCatching {
                    context.startActivity(
                        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    )
                }
            }
            IncomingCallNotification.ACTION_DECLINE, IncomingCallNotification.ACTION_HANGUP -> {
                if (ringing != null) CallRegistry.decline(ringing) else CallRegistry.end(call)
                IncomingCallNotification.dismiss(context)
            }
            IncomingCallNotification.ACTION_SPEAKER -> {
                CallRegistry.setSpeaker(CallRegistry.audioRoute != android.telecom.CallAudioState.ROUTE_SPEAKER)
            }
        }
    }
}
