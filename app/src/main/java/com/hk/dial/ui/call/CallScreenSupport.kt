package com.hk.dial.ui.call

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.hk.dial.telecom.CallRegistry

/** In-call surface driven by the real Telecom calls from [CallRegistry]. */

internal const val CallGlassTint = 0.78f

internal fun morphSpec(mode: com.hk.dial.ui.scale.GpuMode): AnimationSpec<Float> = when {
    mode.minimalAnimations -> tween(0)
    mode.shortTransitions -> tween(140, easing = FastOutSlowInEasing)
    else -> spring(dampingRatio = 0.84f, stiffness = 320f)
}


internal const val MIN_DTMF_MILLIS = 130L

internal fun formatElapsed(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}
