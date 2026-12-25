package com.hk.dial.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.telecom.TelecomManager
import android.util.Log

/**
 * Receives Telecom's missed-call notification broadcast so Dial owns the
 * missed-call notification instead of the system posting a duplicate.
 */
class MissedCallNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelecomManager.ACTION_SHOW_MISSED_CALLS_NOTIFICATION) return
        Log.i("DialCalls", "Received SHOW_MISSED_CALLS_NOTIFICATION; Dial handles missed notifications")
    }
}
