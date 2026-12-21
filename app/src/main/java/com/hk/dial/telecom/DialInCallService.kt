package com.hk.dial.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.hk.dial.MainActivity

/**
 * Dialer-role in-call service. Telecom binds this while Dial is the default dialer;
 * it keeps [CallRegistry] in sync and brings the in-call surface to the front.
 */
class DialInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        CallRegistry.attach(this)
    }

    override fun onDestroy() {
        CallRegistry.detach()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        CallRegistry.add(call)
        if (call.details?.callDirection == Call.Details.DIRECTION_INCOMING && call.state == Call.STATE_RINGING) {
            // Ringing calls start as a notification; tapping it (or the full-screen intent)
            // brings the Compose call surface forward through MainActivity.
            IncomingCallNotification.show(this, call)
        } else {
            showCallUi()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        IncomingCallNotification.dismiss(this)
        CallRegistry.remove(call)
    }

    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        CallRegistry.updateAudio(audioState)
    }

    override fun onMuteStateChanged(isMuted: Boolean) {
        super.onMuteStateChanged(isMuted)
        CallRegistry.updateAudio(callAudioState)
    }

    private fun showCallUi() {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
        runCatching { startActivity(intent) }
    }
}
