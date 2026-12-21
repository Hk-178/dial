package com.hk.dial.ui.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.hk.dial.ui.components.DialText as Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.ui.calls.DockClearance
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

private const val PREFS = "dial_settings"

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val keypadTones = remember { mutableStateOf(prefs.getBoolean("keypad_tones", true)) }
    val haptics = remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    val sortOrder = remember { mutableStateOf(prefs.getString("sort_order", "First name") ?: "First name") }
    val nameFormat = remember { mutableStateOf(prefs.getString("name_format", "First name first") ?: "First name first") }
    val colors = LocalGlassColors.current

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(
                modifier = Modifier.size(40.dp),
                shape = androidx.compose.foundation.shape.CircleShape,
                emphasis = GlassEmphasis.Regular,
                onClick = onBack,
            ) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            Text("Settings", style = IosTypography.largeTitle, color = colors.content)
        }
        Spacer(Modifier.height(20.dp))

        SettingsGroup {
            ToggleRow("Keypad tones", keypadTones.value) {
                keypadTones.value = it; prefs.edit().putBoolean("keypad_tones", it).apply()
            }
            Divider()
            ToggleRow("Haptic feedback", haptics.value) {
                haptics.value = it; prefs.edit().putBoolean("haptics", it).apply()
            }
        }

        Spacer(Modifier.height(16.dp))
        SettingsGroup {
            ChevronRow("Contact sort order", sortOrder.value) {
                val next = if (sortOrder.value == "First name") "Last name" else "First name"
                sortOrder.value = next; prefs.edit().putString("sort_order", next).apply()
            }
            Divider()
            ChevronRow("Name display format", nameFormat.value) {
                val next = if (nameFormat.value == "First name first") "Last name first" else "First name first"
                nameFormat.value = next; prefs.edit().putString("name_format", next).apply()
            }
        }

        Spacer(Modifier.height(16.dp))
        SettingsGroup {
            ChevronRow("About / licences", "Glasmio & SF Symbols") { }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            "Uses Glasmio (github.com/neoruaa/Glasmio) and Apple SF Symbols assets as bundled by Glasmio.",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}

@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    val colors = LocalGlassColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.elevatedBackground)
    ) { content() }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = IosTypography.body, color = colors.content, modifier = Modifier.weight(1f))
        GlasmioSwitch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
private fun ChevronRow(label: String, value: String, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = IosTypography.body, color = colors.content, modifier = Modifier.weight(1f))
        Text(value, style = IosTypography.subheadline, color = colors.secondaryContent)
        Spacer(Modifier.width(8.dp))
        GlassSurface(
            modifier = Modifier.size(28.dp),
            shape = androidx.compose.foundation.shape.CircleShape,
            emphasis = GlassEmphasis.Regular,
        ) {
            SfIcon("chevron.right", contentDescription = null, size = 12.dp, tint = colors.secondaryContent)
        }
    }
}

@Composable
private fun Divider() {
    val colors = LocalGlassColors.current
    Spacer(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp)
            .height(0.5.dp)
            .background(colors.separator)
    )
}
