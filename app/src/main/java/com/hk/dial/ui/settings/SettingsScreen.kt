package com.hk.dial.ui.settings

import android.content.Context
import android.app.role.RoleManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.telecom.IncomingCallNotification
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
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
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var formatMenuExpanded by remember { mutableStateOf(false) }
    val colors = LocalGlassColors.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefaultDialer by remember { mutableStateOf(runCatching { roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefaultDialer = runCatching { roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)
    }
    val notificationPriority = remember(context) {
        IncomingCallNotification.ensureChannel(context)
        IncomingCallNotification.priorityLabel(context)
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(
                modifier = Modifier.size(40.dp),
                shape = CircleShape,
                emphasis = GlassEmphasis.Regular,
                onClick = onBack,
            ) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("Settings", style = IosTypography.largeTitle, color = colors.content)
        }

        Spacer(Modifier.height(20.dp))
        DialText("Sounds & Haptics", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Keypad tones",
                showTopSeparator = false,
                trailing = {
                    GlasmioSwitch(checked = keypadTones.value, onCheckedChange = {
                        keypadTones.value = it
                        prefs.edit().putBoolean("keypad_tones", it).apply()
                    })
                },
            )
            GlasmioListRow(
                title = "Haptic feedback",
                trailing = {
                    GlasmioSwitch(checked = haptics.value, onCheckedChange = {
                        haptics.value = it
                        prefs.edit().putBoolean("haptics", it).apply()
                    })
                },
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("Contacts", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioMenu(
                expanded = sortMenuExpanded,
                onExpandedChange = { sortMenuExpanded = it },
                itemCount = 2,
                reserveCheckmarkSpace = true,
                anchor = { open ->
                    GlasmioListRow(
                        title = "Contact sort order",
                        detail = sortOrder.value,
                        showTopSeparator = false,
                        onClick = open,
                    )
                },
            ) { backdrop, close ->
                listOf("First name", "Last name").forEach { option ->
                    GlasmioMenuItem(
                        title = option,
                        onClick = {
                            sortOrder.value = option
                            prefs.edit().putString("sort_order", option).apply()
                            close()
                        },
                        checked = sortOrder.value == option,
                        backdrop = backdrop,
                    )
                }
            }
            GlasmioMenu(
                expanded = formatMenuExpanded,
                onExpandedChange = { formatMenuExpanded = it },
                itemCount = 2,
                reserveCheckmarkSpace = true,
                anchor = { open ->
                    GlasmioListRow(
                        title = "Name display format",
                        detail = nameFormat.value,
                        onClick = open,
                    )
                },
            ) { backdrop, close ->
                listOf("First name first", "Last name first").forEach { option ->
                    GlasmioMenuItem(
                        title = option,
                        onClick = {
                            nameFormat.value = option
                            prefs.edit().putString("name_format", option).apply()
                            close()
                        },
                        checked = nameFormat.value == option,
                        backdrop = backdrop,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        DialText("Calling", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Default dialer",
                subtitle = if (isDefaultDialer) "Dial handles your calls" else "Set Dial as your phone app",
                systemName = "phone.fill",
                detail = if (isDefaultDialer) "On" else "Off",
                showTopSeparator = false,
                onClick = if (isDefaultDialer) null else ({
                    val manager = roleManager
                    if (manager != null) {
                        runCatching { roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                    }
                }),
            )
            GlasmioListRow(
                title = "Call notification priority",
                subtitle = "Heads-up and full-screen incoming alerts",
                systemName = "bell.badge",
                detail = notificationPriority,
                showTopSeparator = true,
                onClick = { IncomingCallNotification.openSettings(context) },
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("About", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "About / licences",
                subtitle = "Glasmio & SF Symbols",
                showTopSeparator = false,
            )
        }

        Spacer(Modifier.height(14.dp))
        DialText(
            "Uses Glasmio (github.com/neoruaa/Glasmio) and Apple SF Symbols assets as bundled by Glasmio.",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}
