package com.hk.dial.ui.scale

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min

/**
 * Baseline = Oppo Find X8 (CPH2651), portrait, 560dpi (3.5x), font scale 1.0.
 * Physical 1256x2760px => 359dp x 789dp.
 */
object UiScaleBase {
    const val WIDTH_DP = 359f
    const val HEIGHT_DP = 789f
}

@Immutable
data class UiScale(
    val sx: Float = 1f,
    val sy: Float = 1f,
    val s: Float = 1f,
) {
    /** Scale by width (horizontal spacing/widths). */
    fun w(base: Dp, min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Dp =
        (base.value * sx).dp.clamp(min, max)

    /** Scale by height (vertical spacing/heights). */
    fun h(base: Dp, min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Dp =
        (base.value * sy).dp.clamp(min, max)

    /** Uniform scale (circles/icons/touch targets) to avoid distortion. */
    fun u(base: Dp, min: Dp = Dp.Unspecified, max: Dp = Dp.Unspecified): Dp =
        (base.value * s).dp.clamp(min, max)

    /** Text scale - slightly conservative. */
    fun sp(base: TextUnit, min: TextUnit = TextUnit.Unspecified, max: TextUnit = TextUnit.Unspecified): TextUnit {
        val v = (base.value * s).sp
        return when {
            min != TextUnit.Unspecified && v.value < min.value -> min
            max != TextUnit.Unspecified && v.value > max.value -> max
            else -> v
        }
    }
}

private fun Dp.clamp(min: Dp, max: Dp): Dp = when {
    min != Dp.Unspecified && this < min -> min
    max != Dp.Unspecified && this > max -> max
    else -> this
}

fun uiScaleFor(widthDp: Float, heightDp: Float): UiScale {
    val rawSx = (widthDp / UiScaleBase.WIDTH_DP).coerceIn(0.80f, 1.35f)
    val rawSy = (heightDp / UiScaleBase.HEIGHT_DP).coerceIn(0.80f, 1.35f)
    val rawS = min(rawSx, rawSy).coerceIn(0.85f, 1.25f)
    return UiScale(sx = rawSx, sy = rawSy, s = rawS)
}

val LocalUiScale = staticCompositionLocalOf { UiScale() }

@Composable
fun rememberUiScale(): UiScale {
    val cfg = LocalConfiguration.current
    return uiScaleFor(cfg.screenWidthDp.toFloat(), cfg.screenHeightDp.toFloat())
}
