package com.hk.dial.ui.call

import android.os.SystemClock
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.telecom.TelecomCall
import com.hk.dial.ui.components.DialTonePlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** DTMF tone playback and keypad entry state for an in-call screen. */
internal class CallDtmfState(
    private val scope: CoroutineScope,
    var call: TelecomCall,
    var newCallMode: Boolean,
    var keypadTonesEnabled: Boolean,
) {
    var entered by mutableStateOf("")
    private var pressedDigit by mutableStateOf<Char?>(null)
    private var pressedAt by mutableStateOf(0L)
    private var dtmfStopJob by mutableStateOf<Job?>(null)

    private fun finishDigitTone(digit: Char) {
        if (pressedDigit != digit) return
        pressedDigit = null
        DialTonePlayer.stop()
        if (!newCallMode) CallRegistry.stopDtmf(call.call)
    }

    fun startDigitTone(digit: Char) {
        dtmfStopJob?.cancel()
        dtmfStopJob = null
        if (pressedDigit != null) {
            DialTonePlayer.stop()
            if (!newCallMode) CallRegistry.stopDtmf(call.call)
        }
        entered += digit
        pressedDigit = digit
        pressedAt = SystemClock.uptimeMillis()
        if (keypadTonesEnabled) DialTonePlayer.start(digit)
        if (!newCallMode) CallRegistry.playDtmf(call.call, digit)
    }

    fun stopDigitTone() {
        val digit = pressedDigit ?: return
        val elapsed = SystemClock.uptimeMillis() - pressedAt
        val remaining = MIN_DTMF_MILLIS - elapsed
        if (remaining > 0) {
            dtmfStopJob = scope.launch {
                delay(remaining)
                finishDigitTone(digit)
            }
        } else {
            finishDigitTone(digit)
        }
    }

    fun cancel() {
        dtmfStopJob?.cancel()
        dtmfStopJob = null
        if (pressedDigit != null) {
            pressedDigit = null
            DialTonePlayer.stop()
            if (!newCallMode) CallRegistry.stopDtmf(call.call)
        }
    }
}
