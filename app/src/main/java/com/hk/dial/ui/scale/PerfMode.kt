package com.hk.dial.ui.scale

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class GpuMode(val label: String) {
    FULL("Full"),
    REDUCED("Reduced"),
    MINIMUM("Minimum");

    /** Skip live backdrop capture layer (saves GPU). */
    val disableBackdropCapture: Boolean get() = this != FULL
    /** Use short, simple page transitions. */
    val shortTransitions: Boolean get() = this == REDUCED
    /** No animations at all. */
    val minimalAnimations: Boolean get() = this == MINIMUM
    /** Use Glasmio reduceTransparency (opaque surfaces, skips backdrop/refraction). */
    val reduceTransparency: Boolean get() = this == MINIMUM
    /** Disable liquid glass/refraction effects. */
    val disableLiquidGlass: Boolean get() = this == MINIMUM
    /** Prefer a solid or pre-rendered background over live blur. */
    val preRenderedBackground: Boolean get() = this == MINIMUM
}

object PerfMode {
    private const val PREFS = "dial_settings"
    private const val KEY_ENABLED = "reduce_effects"
    private const val KEY_MODE = "gpu_mode"

    var enabled by mutableStateOf(false)
        private set

    var mode by mutableStateOf(GpuMode.REDUCED)
        private set

    val effective: GpuMode
        get() = if (enabled) mode else GpuMode.FULL

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val defaultEnabled = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        enabled = prefs.getBoolean(KEY_ENABLED, defaultEnabled)
        val raw = prefs.getString(KEY_MODE, null)
        val migrated = raw?.let { migrateMode(it) }
        mode = migrated ?: if (defaultEnabled) GpuMode.MINIMUM else GpuMode.REDUCED
        // Rewrite legacy names (MAXIMUM/BETTER/MEDIUM/LOW/LOWEST) once.
        if (raw != null && migrated != null && migrated.name != raw) {
            prefs.edit().putString(KEY_MODE, migrated.name).apply()
        }
    }

    /** Maps the old five-level names onto the three current modes. */
    private fun migrateMode(raw: String): GpuMode? = when (raw) {
        GpuMode.FULL.name, "MAXIMUM", "BETTER" -> GpuMode.FULL
        GpuMode.REDUCED.name, "MEDIUM" -> GpuMode.REDUCED
        GpuMode.MINIMUM.name, "LOW", "LOWEST" -> GpuMode.MINIMUM
        else -> runCatching { GpuMode.valueOf(raw) }.getOrNull()
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun setMode(context: Context, value: GpuMode) {
        mode = value
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_MODE, value.name).apply()
    }
}
