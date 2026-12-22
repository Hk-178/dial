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
            showIncoming(call)
        } else {
            IncomingCallOverlay.dismiss(this)
            showCallUi()
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        IncomingCallNotification.dismiss(this)
        IncomingCallOverlay.dismiss(this)
        CallRegistry.remove(call)
    }

    private fun showIncoming(call: Call) {
        val km = getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val locked = km?.isKeyguardLocked == true
        val power = getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        val interactive = power?.isInteractive == true
        val canOverlay = IncomingCallOverlay.canShow(this)
        val details = call.details
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        val name = details?.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
            ?: details?.callerDisplayName?.takeIf { it.isNotBlank() }

        val useOverlay = interactive && !locked && canOverlay
        if (useOverlay) {
            IncomingCallOverlay.show(this, number, name, isWifi = false)
            // Keep a proper CallStyle incoming notification in shade/panel (no duplicate full-screen banner).
            IncomingCallNotification.show(this, call, fullScreen = false)
        } else {
            IncomingCallOverlay.dismiss(this)
            // Locked/screen off/no overlay permission: rely on CallStyle + full-screen intent.
            IncomingCallNotification.show(this, call, fullScreen = true)
        }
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
