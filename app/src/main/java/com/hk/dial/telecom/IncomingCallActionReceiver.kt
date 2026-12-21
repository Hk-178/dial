package com.hk.dial.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.Call
import com.hk.dial.MainActivity

/** Notification actions for a ringing call. */
class IncomingCallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val call = CallRegistry.calls.firstOrNull {
            it.incoming && it.state == Call.STATE_RINGING
        }?.call ?: return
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
            IncomingCallNotification.ACTION_DECLINE -> {
                CallRegistry.decline(call)
                IncomingCallNotification.dismiss(context)
            }
        }
    }
}
