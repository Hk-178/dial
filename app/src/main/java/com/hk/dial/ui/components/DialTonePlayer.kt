package com.hk.dial.ui.components

import android.media.AudioManager
import android.media.ToneGenerator

/**
 * One tone stream for every keypad in the app: the dial pad and the in-call
 * DTMF pad share this generator, so their tones never overlap or differ.
 */
object DialTonePlayer {
    private var tone: ToneGenerator? = null

    private fun generator(): ToneGenerator? {
        tone?.let { return it }
        return runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 70) }
            .getOrNull()
            ?.also { tone = it }
    }

    /** Starts [digit]'s tone; -1 keeps it playing until [stop] (key-press DTMF). */
    fun start(digit: Char, durationMs: Int = -1): Boolean =
        runCatching { generator()?.startTone(toneFor(digit), durationMs) == true }.getOrDefault(false)

    fun stop() {
        runCatching { tone?.stopTone() }
    }

    /** DTMF tone id for a dialpad key, shared by both keypads. */
    fun toneFor(digit: Char): Int = when (digit) {
        '1' -> ToneGenerator.TONE_DTMF_1
        '2' -> ToneGenerator.TONE_DTMF_2
        '3' -> ToneGenerator.TONE_DTMF_3
        '4' -> ToneGenerator.TONE_DTMF_4
        '5' -> ToneGenerator.TONE_DTMF_5
        '6' -> ToneGenerator.TONE_DTMF_6
        '7' -> ToneGenerator.TONE_DTMF_7
        '8' -> ToneGenerator.TONE_DTMF_8
        '9' -> ToneGenerator.TONE_DTMF_9
        '0' -> ToneGenerator.TONE_DTMF_0
        '*' -> ToneGenerator.TONE_DTMF_S
        else -> ToneGenerator.TONE_DTMF_P
    }
}
