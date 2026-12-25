package com.hk.dial.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.Call
import android.util.Log

/**
 * Every call notification Dial posts:
 * - the foreground-service notification for the live call (ongoing call controls
 *   when one exists, otherwise the ringing call);
 * - a second incoming-call notification while a call is waiting;
 * - grouped missed-call notifications with call back / message actions.
 */
object CallNotifications {
    internal const val TAG = "DialCalls"

    const val CHANNEL_ID = "incoming_calls"
    const val CHANNEL_ID_ONGOING = "ongoing_calls"
    const val CHANNEL_ID_MISSED = "missed_calls"

    /** Used while the in-app overlay banner is already alerting: no heads-up duplicate. */
    internal const val CHANNEL_ID_INCOMING_QUIET = "incoming_calls_banner_shown"

    private const val INCOMING_ID = 4101
    internal const val MISSED_SUMMARY_ID = 4102
    internal const val MISSED_ID = 4103
    private const val ONGOING_ID = 4104
    internal const val MISSED_GROUP = "com.hk.dial.MISSED_CALLS"
    internal const val UNKNOWN_NUMBER = "unknown"

    const val ACTION_ANSWER = "com.hk.dial.CALL_ANSWER"
    const val ACTION_DECLINE = "com.hk.dial.CALL_DECLINE"
    const val ACTION_HANGUP = "com.hk.dial.CALL_HANGUP"
    const val ACTION_MUTE = "com.hk.dial.CALL_MUTE"
    const val ACTION_SPEAKER = "com.hk.dial.CALL_SPEAKER"
    const val ACTION_CALL_BACK = "com.hk.dial.CALL_BACK"
    const val ACTION_MESSAGE = "com.hk.dial.CALL_MESSAGE"
    const val ACTION_MISSED_DISMISSED = "com.hk.dial.MISSED_DISMISSED"

    const val EXTRA_CALL_ID = "call_id"
    const val EXTRA_NUMBER = "number"
    const val EXTRA_OPEN_RECENTS = "open_recents"

    /** Whether a ringing notification may use a full-screen intent (no overlay is showing). */
    @Volatile
    var incomingFullScreenIntent: Boolean = true


    private val ongoingStates = setOf(
        Call.STATE_ACTIVE,
        Call.STATE_DIALING,
        Call.STATE_CONNECTING,
        Call.STATE_HOLDING,
    )

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: run {
            Log.e(TAG, "NotificationManager unavailable; cannot create channels")
            return
        }
        try {
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                        description = "Incoming call alerts"
                        setSound(null, null)
                        enableVibration(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                )
            }
            if (manager.getNotificationChannel(CHANNEL_ID_ONGOING) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID_ONGOING, "Ongoing calls", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Ongoing call controls"
                        setSound(null, null)
                        enableVibration(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                )
            }
            if (manager.getNotificationChannel(CHANNEL_ID_INCOMING_QUIET) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID_INCOMING_QUIET,
                        "Incoming calls (banner shown)",
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply {
                        description = "Incoming calls while Dial's own banner is already showing"
                        setSound(null, null)
                        enableVibration(false)
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                )
            }
            if (manager.getNotificationChannel(CHANNEL_ID_MISSED) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID_MISSED, "Missed calls", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Missed calls with call back and message actions"
                        lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    },
                )
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Could not create notification channels", t)
        }
    }

    /**
     * Rebuilds call notifications from every call the registry currently knows about:
     * the ongoing call keeps the foreground-service slot, a waiting call gets its own
     * incoming notification, and a lone ringing call owns the slot itself.
     */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val live = CallRegistry.calls.filter {
            it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING
        }
        val ringing = live.firstOrNull { it.incoming && it.state == Call.STATE_RINGING }
        val active = live.firstOrNull { it.isConference }
            ?: live.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: live.firstOrNull { it.state in ongoingStates }
        try {
            when {
                active != null -> {
                    if (ringing != null) {
                        postSecondary(app, INCOMING_ID, buildIncoming(app, ringing))
                    } else {
                        cancelNotification(app, INCOMING_ID)
                    }
                    postForeground(app, ONGOING_ID, buildOngoing(app, active))
                }
                ringing != null -> {
                    cancelNotification(app, ONGOING_ID)
                    postForeground(app, INCOMING_ID, buildIncoming(app, ringing))
                }
                else -> {
                    stopForeground()
                    cancelNotification(app, INCOMING_ID)
                    cancelNotification(app, ONGOING_ID)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Could not refresh call notification", t)
        }
    }

    /** Removes the ringing-call notification (in-call notification stays under refresh()). */
    fun cancelIncomingNotification(context: Context) {
        cancelNotification(context, INCOMING_ID)
    }

    private fun cancelNotification(context: Context, id: Int) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.cancel(id)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not cancel notification $id", t)
        }
    }

    private fun stopForeground() {
        val service = CallRegistry.service ?: return
        try {
            service.stopForeground(Service.STOP_FOREGROUND_REMOVE)
        } catch (t: Throwable) {
            Log.e(TAG, "stopForeground failed", t)
        }
    }

    private fun postForeground(context: Context, id: Int, notification: Notification) {
        ensureChannels(context)
        if (!canPostNotifications(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; the call notification will not be visible")
        }
        val service = CallRegistry.service
        if (service != null) {
            try {
                service.startForeground(
                    id,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL,
                )
                return
            } catch (t: Throwable) {
                Log.e(TAG, "startForeground(phoneCall) failed; falling back to a plain notification", t)
            }
        } else {
            Log.w(TAG, "InCallService is not attached; posting a plain notification")
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (manager == null) {
            Log.e(TAG, "NotificationManager unavailable; cannot post call notification")
            return
        }
        try {
            manager.notify(id, notification)
        } catch (t: Throwable) {
            Log.e(TAG, "Posting call notification failed", t)
        }
    }

    private fun postSecondary(context: Context, id: Int, notification: Notification) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: run {
            Log.e(TAG, "NotificationManager unavailable; cannot post secondary call notification")
            return
        }
        try {
            manager.notify(id, notification)
        } catch (t: Throwable) {
            Log.e(TAG, "Posting secondary call notification ($id) failed", t)
        }
    }

    private fun buildIncoming(context: Context, call: TelecomCall): Notification =
        CallNotificationBuilders.buildIncoming(context, call)

    private fun buildOngoing(context: Context, call: TelecomCall): Notification =
        CallNotificationBuilders.buildOngoing(context, call)

    // ---- missed calls ----

    fun showMissed(context: Context, number: String, name: String?) =
        CallNotificationMissed.showMissed(context, number, name)

    /** Removes a number's missed entry and notification (delete intent, call back, message). */
    fun removeMissed(context: Context, number: String) =
        CallNotificationMissed.removeMissed(context, number)

    /** Clears every missed-call notification; called when Recents is opened. */
    fun clearMissed(context: Context) = CallNotificationMissed.clearMissed(context)

    /** Cancels Telecom's system missed-call notification only when Recents is visible. */
    fun cancelSystemMissedNotification(context: Context) =
        CallNotificationMissed.cancelSystemMissedNotification(context)


    fun canPostNotifications(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canUseFullScreenIntent(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true
            } catch (t: Throwable) {
                Log.e(TAG, "canUseFullScreenIntent check failed", t)
                false
            }
        } else {
            true
        }

    fun priorityLabel(context: Context): String {
        val importance = try {
            context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(CHANNEL_ID)?.importance
        } catch (t: Throwable) {
            Log.e(TAG, "Could not read channel importance", t)
            null
        }
        return when (importance) {
            NotificationManager.IMPORTANCE_NONE -> "Off"
            NotificationManager.IMPORTANCE_MIN -> "Silent"
            NotificationManager.IMPORTANCE_LOW -> "Quiet"
            NotificationManager.IMPORTANCE_DEFAULT -> "Default"
            NotificationManager.IMPORTANCE_HIGH, NotificationManager.IMPORTANCE_MAX -> "Urgent"
            else -> "High"
        }
    }

    fun openSettings(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channelExists = try {
            manager?.getNotificationChannel(CHANNEL_ID) != null
        } catch (t: Throwable) {
            Log.e(TAG, "Could not read notification channel", t)
            false
        }
        val intent = if (channelExists) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not open notification settings", t)
        }
    }

    /** Opens the "Full screen intents" access page for Dial (Android 14+). */
    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        val intent = Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not open full-screen intent settings", t)
        }
    }


}
