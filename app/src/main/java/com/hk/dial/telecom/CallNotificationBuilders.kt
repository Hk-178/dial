package com.hk.dial.telecom

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.telecom.Call
import android.telecom.CallAudioState
import android.util.Log
import android.util.LruCache
import com.hk.dial.MainActivity
import com.hk.dial.R
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.data.directory.identityFor

/** Builds the incoming/ongoing call notifications and their intents and caller identities. */
internal object CallNotificationBuilders {
    private val photoCache = LruCache<String, Bitmap>(8)

    fun buildIncoming(context: Context, call: TelecomCall): Notification {
        val open = openAppIntent(context)
        val answer = answerIntent(context, call.id)
        val decline = actionIntent(context, CallNotifications.ACTION_DECLINE, call.id)
        val caller = person(context, call)
        val style = Notification.CallStyle.forIncomingCall(caller, decline, answer)
            .setAnswerButtonColorHint(Color.GREEN)
            .setDeclineButtonColorHint(Color.RED)
        // While the custom overlay banner is alerting, keep the shade card quiet so
        // the user doesn't get two popups for the same call.
        val channel = if (CallNotifications.incomingFullScreenIntent) CallNotifications.CHANNEL_ID else CallNotifications.CHANNEL_ID_INCOMING_QUIET
        val builder = Notification.Builder(context, channel)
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
        if (CallNotifications.incomingFullScreenIntent && CallNotifications.canUseFullScreenIntent(context)) {
            builder.setFullScreenIntent(open, true)
        }
        return builder.build()
    }

    fun buildOngoing(context: Context, call: TelecomCall): Notification {
        val open = openAppIntent(context)
        val hangup = actionIntent(context, CallNotifications.ACTION_HANGUP, call.id)
        val mute = actionIntent(context, CallNotifications.ACTION_MUTE, call.id)
        val speaker = actionIntent(context, CallNotifications.ACTION_SPEAKER, call.id)
        val muted = CallRegistry.muted
        val speakerOn = CallRegistry.audioRoute == CallAudioState.ROUTE_SPEAKER
        val isConference = call.isConference
        val caller = if (isConference) conferencePerson(context, call) else person(context, call)
        val contentText = if (isConference) conferenceParticipantsText(context, call) else call.number

        val builder = Notification.Builder(context, CallNotifications.CHANNEL_ID_ONGOING)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setContentTitle(caller.name)
            .setContentText(contentText)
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
        val connectedAt = if (isConference) {
            CallRegistry.conferenceConnectedAt(call) ?: call.connectedAt
        } else {
            call.connectedAt
        }
        if (connectedAt != null && (call.state == Call.STATE_ACTIVE || call.state == Call.STATE_HOLDING)) {
            builder.setUsesChronometer(true)
            builder.setWhen(connectedAt)
            builder.setShowWhen(true)
        }
        return builder.build()
    }

    // ---- helpers ----

    fun openAppIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** Answer is delivered to MainActivity, which performs it on the call with this id. */
    fun answerIntent(context: Context, callId: Long): PendingIntent =
        PendingIntent.getActivity(
            context,
            "answer:$callId".hashCode(),
            Intent(context, MainActivity::class.java)
                .setAction(CallNotifications.ACTION_ANSWER)
                .putExtra(CallNotifications.EXTRA_CALL_ID, callId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun actionIntent(context: Context, action: String, callId: Long): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            action.hashCode() * 31 + callId.hashCode(),
            Intent(context, IncomingCallActionReceiver::class.java)
                .setAction(action)
                .putExtra(CallNotifications.EXTRA_CALL_ID, callId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun person(context: Context, call: TelecomCall): Person {
        val identity = NumberDirectory.get(context).snapshot.value
            .identityFor(call.number, call.countryIso, fallbackName = call.name, fallbackPhotoUri = call.photoUri)
        val builder = Person.Builder()
            .setKey(call.number)
            .setName(identity.name ?: call.number.ifBlank { "Unknown caller" })
            .setImportant(true)
        val icon = personIcon(context, identity.photoUri)
        if (icon != null) builder.setIcon(icon)
        return builder.build()
    }

    /** Conference calls get their own live-alert identity instead of a blank number. */
    fun conferencePerson(context: Context, call: TelecomCall): Person =
        Person.Builder()
            .setKey("conference:${call.id}")
            .setName("Conference call")
            .setIcon(Icon.createWithResource(context, R.drawable.ic_person_notification))
            .setImportant(true)
            .build()

    fun conferenceParticipantsText(context: Context, call: TelecomCall): String {
        val children = CallRegistry.conferenceChildren(call)
        if (children.isEmpty()) return "${call.name ?: "Conference"}"
        val directory = NumberDirectory.get(context).snapshot.value
        val names = children.map { child ->
            directory.identityFor(child.number, child.countryIso, fallbackName = child.name).name
                ?: child.number.ifBlank { "Unknown" }
        }
        return names.distinct().joinToString(", ")
    }

    fun personIcon(context: Context, photoUri: String?): Icon? {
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
            Log.e(CallNotifications.TAG, "Could not load contact photo $uri", t)
            Icon.createWithResource(context, R.drawable.ic_person_notification)
        }
    }
}
