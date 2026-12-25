package com.hk.dial.telecom

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.util.Log
import com.hk.dial.MainActivity
import com.hk.dial.R

/** Grouped missed-call notifications with call back / message actions. */
internal object CallNotificationMissed {
    private val TAG = CallNotifications.TAG
    private val CHANNEL_ID_MISSED = CallNotifications.CHANNEL_ID_MISSED
    private val MISSED_SUMMARY_ID = CallNotifications.MISSED_SUMMARY_ID
    private val MISSED_ID = CallNotifications.MISSED_ID
    private val MISSED_GROUP = CallNotifications.MISSED_GROUP
    private val ACTION_CALL_BACK = CallNotifications.ACTION_CALL_BACK
    private val ACTION_MESSAGE = CallNotifications.ACTION_MESSAGE
    private val ACTION_MISSED_DISMISSED = CallNotifications.ACTION_MISSED_DISMISSED
    private val EXTRA_NUMBER = CallNotifications.EXTRA_NUMBER
    private val EXTRA_OPEN_RECENTS = CallNotifications.EXTRA_OPEN_RECENTS
    private val UNKNOWN_NUMBER = CallNotifications.UNKNOWN_NUMBER

    private data class MissedEntry(val name: String?, val time: Long)

    /** Missed calls per number, oldest first. */
    private val missed = LinkedHashMap<String, MutableList<MissedEntry>>()

    fun showMissed(context: Context, number: String, name: String?) {
        val app = context.applicationContext
        CallNotifications.ensureChannels(app)
        val key = number.ifBlank { UNKNOWN_NUMBER }
        missed.getOrPut(key) { mutableListOf() }.add(MissedEntry(name, System.currentTimeMillis()))
        // Only the number that just missed is rebuilt; the others stay untouched.
        postMissedNumber(app, key)
        // Telecom posts its own missed-call notification; ours supersedes it.
        cancelSystemMissedNotification(app)
    }

    /**
     * Removes Telecom's generic missed-call notification so it doesn't duplicate Dial's.
     * Telecom posts it around the same time as the disconnect callback, so retry.
     */
    private fun cancelSystemMissedNotification(context: Context) {
        val handler = Handler(Looper.getMainLooper())
        val attempt = object : Runnable {
            private var tries = 0
            override fun run() {
                val telecom = context.getSystemService(android.telecom.TelecomManager::class.java)
                if (telecom == null) {
                    Log.e(TAG, "TelecomManager unavailable; cannot clear its missed-call notification")
                    return
                }
                try {
                    telecom.cancelMissedCallsNotification()
                    Log.i(TAG, "Cancelled Telecom's missed-call notification (attempt ${tries + 1})")
                } catch (t: Throwable) {
                    Log.e(TAG, "Could not cancel Telecom's missed-call notification", t)
                    return
                }
                tries++
                if (tries < 2) handler.postDelayed(this, 1500)
            }
        }
        handler.postDelayed(attempt, 500)
    }

    /** Removes a number's missed entry and notification (delete intent, call back, message). */
    fun removeMissed(context: Context, number: String) {
        val key = number.ifBlank { UNKNOWN_NUMBER }
        Log.i(TAG, "Removing missed notification for $key")
        missed.remove(key)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager == null) {
            Log.e(TAG, "NotificationManager unavailable; cannot remove missed notification")
            return
        }
        try {
            manager.cancel(missedTag(key), MISSED_ID)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not cancel missed notification for $key", t)
        }
    }

    /** Clears every missed-call notification; called when Recents is opened. */
    fun clearMissed(context: Context) {
        Log.i(TAG, "Clearing missed notifications (${missed.size} tracked entries)")
        missed.clear()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            // Sweep posted notifications too, so stale ones survive a process restart
            // (4102 is the legacy group summary from older builds).
            manager.activeNotifications
                ?.filter { it.id == MISSED_ID || it.id == MISSED_SUMMARY_ID }
                ?.forEach { manager.cancel(it.tag, it.id) }
            manager.cancel(MISSED_SUMMARY_ID)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not clear missed-call notifications", t)
        }
    }

    private fun postMissedNumber(context: Context, key: String) {
        val entries = missed[key] ?: return
        if (!CallNotifications.canPostNotifications(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; missed-call notification will not be visible")
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: run {
            Log.e(TAG, "NotificationManager unavailable; cannot post missed call")
            return
        }
        try {
            val latest = entries.last()
            val display = entries.lastOrNull { !it.name.isNullOrBlank() }?.name ?: key
            val countText = if (entries.size == 1) "Missed call" else "${entries.size} missed calls"
            val builder = Notification.Builder(context, CHANNEL_ID_MISSED)
                .setSmallIcon(R.drawable.ic_call_notification)
                .setContentTitle(display)
                .setContentText(countText)
                .setWhen(latest.time)
                .setShowWhen(true)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_MISSED_CALL)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setGroup(MISSED_GROUP)
                .setContentIntent(recentsIntent(context))
                .setDeleteIntent(missedDeleteIntent(context, key))
                .setStyle(
                    Notification.InboxStyle()
                        .setSummaryText(countText)
                        .apply {
                            entries.takeLast(5).forEach { addLine(timeLabel(context, it.time)) }
                        },
                )
            missedActionIntent(context, ACTION_CALL_BACK, key)?.let { intent ->
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_call_notification),
                        "Call back",
                        intent,
                    ).build(),
                )
            }
            missedActionIntent(context, ACTION_MESSAGE, key)?.let { intent ->
                builder.addAction(
                    Notification.Action.Builder(
                        Icon.createWithResource(context, R.drawable.ic_message),
                        "Message",
                        intent,
                    ).build(),
                )
            }
            manager.notify(missedTag(key), MISSED_ID, builder.build())
            Log.i(TAG, "Posted missed call for $key (${entries.size} entries)")
        } catch (t: Throwable) {
            Log.e(TAG, "Posting missed-call notification for $key failed", t)
        }
    }

    private fun missedTag(key: String): String = "missed:$key"

    private fun timeLabel(context: Context, time: Long): String =
        DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_TIME)

    private fun recentsIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            2,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_RECENTS, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun missedDeleteIntent(context: Context, key: String): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            "dismiss:$key".hashCode(),
            Intent(context, IncomingCallActionReceiver::class.java)
                .setAction(ACTION_MISSED_DISMISSED)
                .putExtra(EXTRA_NUMBER, key),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Call back / message open MainActivity, which clears the missed entry and launches the target. */
    private fun missedActionIntent(context: Context, action: String, number: String): PendingIntent? {
        if (number.isBlank() || number == UNKNOWN_NUMBER) return null
        return try {
            PendingIntent.getActivity(
                context,
                (action + number).hashCode(),
                Intent(context, MainActivity::class.java)
                    .setAction(action)
                    .putExtra(EXTRA_NUMBER, number)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Could not build $action intent for $number", t)
            null
        }
    }
}
