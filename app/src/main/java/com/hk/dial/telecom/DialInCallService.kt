package com.hk.dial.telecom

import android.content.Intent
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.util.Log
import com.hk.dial.MainActivity
import com.hk.dial.data.directory.NumberDirectory
import com.hk.dial.data.directory.identityFor

/**
 * Dialer-role in-call service. Telecom binds this while Dial is the default dialer;
 * it keeps [CallRegistry] in sync, runs the call as a phoneCall foreground service
 * and brings the in-call surface to the front.
 */
class DialInCallService : InCallService() {
    override fun onCreate() {
        super.onCreate()
        CallRegistry.attach(this)
    }

    override fun onDestroy() {
        IncomingCallOverlay.dismiss(this)
        CallRegistry.detach()
        super.onDestroy()
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        val ringingIncoming = call.details?.callDirection == Call.Details.DIRECTION_INCOMING &&
            call.state == Call.STATE_RINGING
        if (ringingIncoming) {
            val number = call.details?.handle?.schemeSpecificPart.orEmpty()
            if (com.hk.dial.data.blocking.BlockedNumberStore.isBlocked(this, number)) {
                // The registry rejects it; make sure nothing rings or pops first.
                Log.i(TAG, "Blocked incoming call from $number")
                IncomingCallOverlay.dismiss(this)
                CallNotifications.incomingFullScreenIntent = false
            } else if (CallNotifications.canPostNotifications(this)) {
                prepareIncomingUi(call)
            } else {
                // Without notification permission there is no ringing UI in the shade or
                // on the lock screen; open the in-call screen directly so it can be answered.
                Log.w(TAG, "POST_NOTIFICATIONS denied; opening the in-call screen instead")
                IncomingCallOverlay.dismiss(this)
                CallNotifications.incomingFullScreenIntent = false
                showCallUi()
            }
        } else {
            IncomingCallOverlay.dismiss(this)
        }
        // add() refreshes the foreground notification with the state prepared above.
        CallRegistry.add(call)
        if (!ringingIncoming) showCallUi()
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        CallRegistry.remove(call)
    }

    /**
     * Decides between the custom overlay banner and the system full-screen incoming
     * notification, then lets the foreground notification reflect that choice.
     */
    private fun prepareIncomingUi(call: Call) {
        val keyguard = getSystemService(android.content.Context.KEYGUARD_SERVICE) as? android.app.KeyguardManager
        val locked = keyguard?.isKeyguardLocked == true
        val power = getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager
        val interactive = power?.isInteractive == true
        val canOverlay = IncomingCallOverlay.canShow(this)
        val details = call.details
        val number = details?.handle?.schemeSpecificPart.orEmpty()
        val country = com.hk.dial.util.phoneCountryIso(this, details?.accountHandle)
        val name = NumberDirectory.get(this).snapshot.value
            .identityFor(
                number = number,
                countryIso = country,
                fallbackName = details?.contactDisplayName?.toString()?.takeIf { it.isNotBlank() }
                    ?: details?.callerDisplayName?.takeIf { it.isNotBlank() },
                fallbackPhotoUri = details?.contactPhotoUri?.toString(),
            ).name

        // While Dial's own call screen is visible it already shows the incoming
        // call, so neither the overlay banner nor a heads-up should interrupt.
        // A locked phone keeps the full-screen incoming UI.
        val callScreenVisible = com.hk.dial.AppVisibility.resumed && !locked
        val useOverlay = interactive && !locked && canOverlay && !callScreenVisible
        Log.i(
            TAG,
            "Incoming UI: overlay=$useOverlay (interactive=$interactive locked=$locked " +
                "canOverlay=$canOverlay appVisible=$callScreenVisible)",
        )
        // With the overlay showing, or the call screen already visible, there is
        // no need for a duplicate full-screen / heads-up banner.
        CallNotifications.incomingFullScreenIntent = !useOverlay && !callScreenVisible
        if (useOverlay) {
            IncomingCallOverlay.show(this, number, name)
        } else {
            IncomingCallOverlay.dismiss(this)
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
                    Intent.FLAG_ACTIVITY_CLEAR_TOP,
            )
        try {
            startActivity(intent)
        } catch (t: Throwable) {
            Log.e(TAG, "Could not open the in-call UI", t)
        }
    }

    private companion object {
        const val TAG = "DialCalls"
    }
}
