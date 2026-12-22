package com.hk.dial.telecom

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.provider.Settings
import com.hk.dial.MainActivity
import com.hk.dial.R

/** Call notifications shown by Dial's InCallService. */
object IncomingCallNotification {
    const val CHANNEL_ID = "incoming_calls"
    const val CHANNEL_ID_ONGOING = "ongoing_calls"
    private const val NOTIFICATION_ID = 4101
    private const val MISSED_NOTIFICATION_ID = 4102
    const val ACTION_ANSWER = "com.hk.dial.CALL_ANSWER"
    const val ACTION_DECLINE = "com.hk.dial.CALL_DECLINE"
    const val ACTION_SPEAKER = "com.hk.dial.CALL_SPEAKER"
    const val ACTION_HANGUP = "com.hk.dial.CALL_HANGUP"
    const val EXTRA_OPEN_CALL = "open_incoming_call"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Incoming calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Incoming and missed calls"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
        if (manager.getNotificationChannel(CHANNEL_ID_ONGOING) == null) {
            val ongoing = NotificationChannel(
                CHANNEL_ID_ONGOING,
                "Ongoing calls",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Ongoing call controls"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(ongoing)
        }
    }

    fun priorityLabel(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return "High"
        val importance = runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(CHANNEL_ID)?.importance
        }.getOrNull()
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
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun canUseFullScreenIntent(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() == true }.getOrDefault(false)
        } else true
    }

    fun show(context: Context, number: String, name: String?, fullScreen: Boolean = true) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_CALL, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun actionIntent(action: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, IncomingCallActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val decline = actionIntent(ACTION_DECLINE)
        val answer = actionIntent(ACTION_ANSWER)

        val caller = Person.Builder()
            .setKey(number)
            .setName(name?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Incoming call" })
            .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher_foreground))
            .setImportant(true)
            .build()

        val style = Notification.CallStyle.forIncomingCall(caller, decline, answer)
            .setAnswerButtonColorHint(android.graphics.Color.GREEN)
            .setDeclineButtonColorHint(android.graphics.Color.RED)

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(caller.name)
            .setContentText(number)
            .setStyle(style)
            .addPerson(caller)
            .setPriority(Notification.PRIORITY_MAX)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)

        val useFs = fullScreen && canUseFullScreenIntent(context)
        if (useFs) builder.setFullScreenIntent(open, true)

        runCatching { manager.notify(NOTIFICATION_ID, builder.build()) }
    }

    fun show(context: Context, call: android.telecom.Call, fullScreen: Boolean = true) {
        val details = call.details ?: return
        show(
            context,
            details.handle?.schemeSpecificPart.orEmpty(),
            details.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
                ?: details.callerDisplayName?.takeIf { it.isNotBlank() },
            fullScreen = fullScreen,
        )
    }

    fun showOngoing(context: Context, number: String, name: String?) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(EXTRA_OPEN_CALL, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun actionIntent(action: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            action.hashCode(),
            Intent(context, IncomingCallActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val hangup = actionIntent(ACTION_HANGUP)
        val speaker = actionIntent(ACTION_SPEAKER)
        val caller = Person.Builder()
            .setKey(number)
            .setName(name?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Call in progress" })
            .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher_foreground))
            .setImportant(true)
            .build()

        val style = Notification.CallStyle.forOngoingCall(caller, hangup)
        val notification = Notification.Builder(context, CHANNEL_ID_ONGOING)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(caller.name)
            .setContentText(number)
            .setStyle(style)
            .addPerson(caller)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(Icon.createWithResource(context, android.R.drawable.ic_lock_silent_mode_off), "Speaker", speaker).build())
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    fun showMissed(context: Context, number: String, name: String?) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val open = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = "Missed call"
        val text = name?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unknown number" }
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MISSED_CALL)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .build()
        runCatching { manager.notify(MISSED_NOTIFICATION_ID, notification) }
    }

    fun dismiss(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
    }
}
