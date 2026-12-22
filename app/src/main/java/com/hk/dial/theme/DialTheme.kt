package com.hk.dial.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.hk.dial.ui.scale.PerfMode
import io.github.neoruaa.glasmio.core.GlasmioTheme
import io.github.neoruaa.glasmio.core.GlassAppearance
import io.github.neoruaa.glasmio.core.defaultGlassColors
import io.github.neoruaa.glasmio.core.glasmioColorScheme

/** Green accent used for the call button, FAB and toggles. */
val DialGreen = Color(0xFF2FBF4A)

/** Missed-call name and arrow colour. */
val DialCoral = Color(0xFFFF6B6B)

/** Starred-contact and favourite tint. */
val DialGold = Color(0xFFFFCC00)

@Composable
fun DialTheme(content: @Composable () -> Unit) {
    val gpu = PerfMode.effective
    GlasmioTheme(
        isDark = true,
        colorScheme = glasmioColorScheme(isDark = true, accent = DialGreen),
        colors = defaultGlassColors(isDark = true, accent = DialGreen),
        appearance = GlassAppearance(
            liquidGlassEnabled = !gpu.disableLiquidGlass,
            reduceTransparency = gpu.reduceTransparency,
        ),
        content = content,
    )
}
