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
import com.hk.dial.MainActivity
import com.hk.dial.R

/** Heads-up/full-screen call notification shown while a Telecom call is ringing. */
object IncomingCallNotification {
    private const val CHANNEL_ID = "incoming_calls"
    private const val NOTIFICATION_ID = 4101
    const val ACTION_ANSWER = "com.hk.dial.CALL_ANSWER"
    const val ACTION_DECLINE = "com.hk.dial.CALL_DECLINE"
    const val EXTRA_OPEN_CALL = "open_incoming_call"

    fun show(context: Context, number: String, name: String?) {
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Incoming calls",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Ringing calls"
                setSound(null, null)
                enableVibration(false)
            }
            manager.createNotificationChannel(channel)
        }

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

        val caller = Person.Builder()
            .setKey(number)
            .setName(name?.takeIf { it.isNotBlank() } ?: "Incoming call")
            .setIcon(Icon.createWithResource(context, R.drawable.ic_launcher_foreground))
            .setImportant(true)
            .build()

        val style = Notification.CallStyle.forIncomingCall(
            caller,
            actionIntent(ACTION_DECLINE),
            actionIntent(ACTION_ANSWER),
        )
            .setAnswerButtonColorHint(android.graphics.Color.GREEN)
            .setDeclineButtonColorHint(android.graphics.Color.RED)

        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(caller.name)
            .setContentText(number)
            .setStyle(style)
            .setPriority(Notification.PRIORITY_MAX)
            .setCategory(Notification.CATEGORY_CALL)
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
    }

    fun show(context: Context, call: android.telecom.Call) {
        val details = call.details ?: return
        show(
            context,
            details.handle?.schemeSpecificPart.orEmpty(),
            details.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
                ?: details.callerDisplayName?.takeIf { it.isNotBlank() },
        )
    }

    fun dismiss(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
    }
}
