package com.hk.dial.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.telecom.Call
import android.telecom.CallAudioState
import android.text.format.DateUtils
import android.util.Log
import android.util.LruCache
import com.hk.dial.MainActivity
import com.hk.dial.R

/**
 * Every call notification Dial posts:
 * - one foreground-service notification for the live call (ringing or ongoing), so the
 *   process stays alive and the call UI survives backgrounding;
 * - grouped missed-call notifications with call back / message actions.
 */
object CallNotifications {
    private const val TAG = "DialCalls"

    const val CHANNEL_ID = "incoming_calls"
    const val CHANNEL_ID_ONGOING = "ongoing_calls"
    const val CHANNEL_ID_MISSED = "missed_calls"

    private const val CALL_NOTIFICATION_ID = 4101
    private const val MISSED_SUMMARY_ID = 4102
    private const val MISSED_ID = 4103
    private const val MISSED_GROUP = "com.hk.dial.MISSED_CALLS"

    const val ACTION_ANSWER = "com.hk.dial.CALL_ANSWER"
    const val ACTION_DECLINE = "com.hk.dial.CALL_DECLINE"
    const val ACTION_HANGUP = "com.hk.dial.CALL_HANGUP"
    const val ACTION_MUTE = "com.hk.dial.CALL_MUTE"
    const val ACTION_SPEAKER = "com.hk.dial.CALL_SPEAKER"

    const val EXTRA_CALL_ID = "call_id"
    const val EXTRA_OPEN_RECENTS = "open_recents"

    /** Whether a ringing notification may use a full-screen intent (no overlay is showing). */
    @Volatile
    var incomingFullScreenIntent: Boolean = true

    private data class MissedEntry(val name: String?, val time: Long)

    /** Missed calls per normalized number, oldest first. */
    private val missed = LinkedHashMap<String, MutableList<MissedEntry>>()
    private val photoCache = LruCache<String, Bitmap>(8)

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
     * Rebuilds the live-call notification from every call the registry currently knows about.
     * Call this after any change (state, details, audio route, mute, call list).
     */
    fun refresh(context: Context) {
        val app = context.applicationContext
        val live = CallRegistry.calls.filter {
            it.state != Call.STATE_DISCONNECTED && it.state != Call.STATE_DISCONNECTING
        }
        val ringing = live.firstOrNull { it.incoming && it.state == Call.STATE_RINGING }
        val ongoing = live.firstOrNull { it.state in ongoingStates }
        try {
            when {
                ringing != null -> postForeground(app, buildIncoming(app, ringing))
                ongoing != null -> postForeground(app, buildOngoing(app, ongoing))
                else -> {
                    stopForeground()
                    cancelCallNotification(app)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Could not refresh call notification", t)
        }
    }

    /** Removes the live-call notification (used when the service goes away). */
    fun cancelCallNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.cancel(CALL_NOTIFICATION_ID)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not cancel call notification", t)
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

    private fun postForeground(context: Context, notification: Notification) {
        ensureChannels(context)
        if (!canPostNotifications(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; the call notification will not be visible")
        }
        val service = CallRegistry.service
        if (service != null) {
            try {
                service.startForeground(
                    CALL_NOTIFICATION_ID,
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
            manager.notify(CALL_NOTIFICATION_ID, notification)
        } catch (t: Throwable) {
            Log.e(TAG, "Posting call notification failed", t)
        }
    }

    private fun buildIncoming(context: Context, call: TelecomCall): Notification {
        val open = openAppIntent(context)
        val answer = actionIntent(context, ACTION_ANSWER, call.id)
        val decline = actionIntent(context, ACTION_DECLINE, call.id)
        val caller = person(context, call)
        val style = Notification.CallStyle.forIncomingCall(caller, decline, answer)
            .setAnswerButtonColorHint(Color.GREEN)
            .setDeclineButtonColorHint(Color.RED)
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(caller.name)
            .setContentText(call.number)
            .setStyle(style)
            .addPerson(caller)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
        if (incomingFullScreenIntent && canUseFullScreenIntent(context)) {
            builder.setFullScreenIntent(open, true)
        }
        return builder.build()
    }

    private fun buildOngoing(context: Context, call: TelecomCall): Notification {
        val open = openAppIntent(context)
        val hangup = actionIntent(context, ACTION_HANGUP, call.id)
        val mute = actionIntent(context, ACTION_MUTE, call.id)
        val speaker = actionIntent(context, ACTION_SPEAKER, call.id)
        val muted = CallRegistry.muted
        val speakerOn = CallRegistry.audioRoute == CallAudioState.ROUTE_SPEAKER
        val caller = person(context, call)

        val builder = Notification.Builder(context, CHANNEL_ID_ONGOING)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(caller.name)
            .setContentText(call.number)
            .setStyle(Notification.CallStyle.forOngoingCall(caller, hangup))
            .addPerson(caller)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, if (muted) R.drawable.ic_mic_off else R.drawable.ic_mic),
                    if (muted) "Unmute" else "Mute",
                    mute,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(context, if (speakerOn) R.drawable.ic_speaker_off else R.drawable.ic_speaker),
                    if (speakerOn) "Speaker off" else "Speaker",
                    speaker,
                ).build(),
            )
        val connectedAt = call.connectedAt
        if (connectedAt != null && (call.state == Call.STATE_ACTIVE || call.state == Call.STATE_HOLDING)) {
            builder.setUsesChronometer(true)
            builder.setWhen(connectedAt)
            builder.setShowWhen(true)
        }
        return builder.build()
    }

    // ---- missed calls ----

    fun showMissed(context: Context, number: String, name: String?) {
        val app = context.applicationContext
        ensureChannels(app)
        val key = number.ifBlank { UNKNOWN_NUMBER }
        missed.getOrPut(key) { mutableListOf() }.add(MissedEntry(name, System.currentTimeMillis()))
        postMissedGroup(app)
    }

    /** Clears every missed-call notification; called when Recents is opened. */
    fun clearMissed(context: Context) {
        missed.clear()
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            // Sweep posted notifications too, so stale ones survive a process restart.
            manager.activeNotifications
                ?.filter { it.id == MISSED_ID || it.id == MISSED_SUMMARY_ID }
                ?.forEach { manager.cancel(it.tag, it.id) }
            manager.cancel(MISSED_SUMMARY_ID)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not clear missed-call notifications", t)
        }
    }

    private fun postMissedGroup(context: Context) {
        if (!canPostNotifications(context)) {
            Log.w(TAG, "POST_NOTIFICATIONS not granted; missed-call notification will not be visible")
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: run {
            Log.e(TAG, "NotificationManager unavailable; cannot post missed calls")
            return
        }
        try {
            var total = 0
            for ((key, entries) in missed) {
                total += entries.size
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
                    .setStyle(
                        Notification.InboxStyle()
                            .setSummaryText(countText)
                            .apply {
                                entries.takeLast(5).forEach { addLine(timeLabel(context, it.time)) }
                            },
                    )
                callBackIntent(context, key)?.let { intent ->
                    builder.addAction(
                        Notification.Action.Builder(
                            Icon.createWithResource(context, R.drawable.ic_call_notification),
                            "Call back",
                            intent,
                        ).build(),
                    )
                }
                messageIntent(context, key)?.let { intent ->
                    builder.addAction(
                        Notification.Action.Builder(
                            Icon.createWithResource(context, R.drawable.ic_message),
                            "Message",
                            intent,
                        ).build(),
                    )
                }
                manager.notify(missedTag(key), MISSED_ID, builder.build())
            }
            val summary = Notification.Builder(context, CHANNEL_ID_MISSED)
                .setSmallIcon(R.drawable.ic_call_notification)
                .setContentTitle(if (total == 1) "1 missed call" else "$total missed calls")
                .setGroup(MISSED_GROUP)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .setContentIntent(recentsIntent(context))
                .build()
            manager.notify(MISSED_SUMMARY_ID, summary)
        } catch (t: Throwable) {
            Log.e(TAG, "Posting missed-call notifications failed", t)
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

    private fun callBackIntent(context: Context, number: String): PendingIntent? {
        if (number.isBlank() || number == UNKNOWN_NUMBER) return null
        val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:${Uri.encode(number)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            PendingIntent.getActivity(
                context,
                "call:$number".hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Could not build call-back intent for $number", t)
            null
        }
    }

    private fun messageIntent(context: Context, number: String): PendingIntent? {
        if (number.isBlank() || number == UNKNOWN_NUMBER) return null
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(number)}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            PendingIntent.getActivity(
                context,
                "sms:$number".hashCode(),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Could not build message intent for $number", t)
            null
        }
    }

    // ---- helpers ----

    private fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun actionIntent(context: Context, action: String, callId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            action.hashCode() * 31 + callId.hashCode(),
            Intent(context, IncomingCallActionReceiver::class.java)
                .setAction(action)
                .putExtra(EXTRA_CALL_ID, callId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun person(context: Context, call: TelecomCall): Person {
        val builder = Person.Builder()
            .setKey(call.number)
            .setName(call.name?.takeIf { it.isNotBlank() } ?: call.number.ifBlank { "Unknown caller" })
            .setImportant(true)
        val icon = personIcon(context, call.photoUri)
        if (icon != null) builder.setIcon(icon)
        return builder.build()
    }

    private fun personIcon(context: Context, photoUri: String?): Icon? {
        val uri = photoUri?.takeIf { it.isNotBlank() }
        if (uri == null) return Icon.createWithResource(context, R.drawable.ic_person_notification)
        photoCache[uri]?.let { return Icon.createWithBitmap(it) }
        return try {
            val parsed = Uri.parse(uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(parsed)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                Icon.createWithResource(context, R.drawable.ic_person_notification)
            } else {
                var sample = 1
                while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 128) sample *= 2
                val options = BitmapFactory.Options().apply { inSampleSize = sample }
                val bitmap = context.contentResolver.openInputStream(parsed)?.use {
                    BitmapFactory.decodeStream(it, null, options)
                }
                if (bitmap != null) {
                    photoCache.put(uri, bitmap)
                    Icon.createWithBitmap(bitmap)
                } else {
                    Icon.createWithResource(context, R.drawable.ic_person_notification)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Could not load contact photo $uri", t)
            Icon.createWithResource(context, R.drawable.ic_person_notification)
        }
    }

    fun canPostNotifications(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canUseFullScreenIntent(context: Context): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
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

    private const val UNKNOWN_NUMBER = "unknown"
}
