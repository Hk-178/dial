package com.hk.dial.ui.scale

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class GpuMode(val label: String) {
    LOWEST("Lowest"),
    LOW("Low"),
    MEDIUM("Medium"),
    BETTER("Better"),
    MAXIMUM("Max");

    /** Skip live backdrop capture layer (saves GPU). */
    val disableBackdropCapture: Boolean get() = this <= MEDIUM
    /** Use simpler page transitions. */
    val simpleTransitions: Boolean get() = this <= MEDIUM
    /** Minimize animations. */
    val minimalAnimations: Boolean get() = this <= LOW
    /** Use Glasmio reduceTransparency (opaque surfaces, skips backdrop/refraction). */
    val reduceTransparency: Boolean get() = this <= LOW
    /** Disable liquid glass/refraction effects. */
    val disableLiquidGlass: Boolean get() = this <= LOWEST
}

object PerfMode {
    private const val PREFS = "dial_settings"
    private const val KEY_ENABLED = "reduce_effects"
    private const val KEY_MODE = "gpu_mode"

    var enabled by mutableStateOf(false)
        private set

    var mode by mutableStateOf(GpuMode.MEDIUM)
        private set

    val effective: GpuMode
        get() = if (enabled) mode else GpuMode.MAXIMUM

    fun load(context: Context) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val defaultEnabled = context.getSystemService(ActivityManager::class.java)?.isLowRamDevice == true
        enabled = prefs.getBoolean(KEY_ENABLED, defaultEnabled)
        val raw = prefs.getString(KEY_MODE, null)
        mode = raw?.let { runCatching { GpuMode.valueOf(it) }.getOrNull() }
            ?: if (defaultEnabled) GpuMode.LOW else GpuMode.MEDIUM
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
