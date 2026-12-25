package com.hk.dial.ui.settings

import android.app.role.RoleManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

@Composable
internal fun PermissionsPage(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = LocalGlassColors.current
    var refresh by remember { mutableStateOf(0) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) refresh++
        }
        val lifecycle = (context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
        lifecycle?.addObserver(obs)
        onDispose { lifecycle?.removeObserver(obs) }
    }

    fun granted(perm: String): Boolean =
        androidx.core.content.ContextCompat.checkSelfPermission(context, perm) == android.content.pm.PackageManager.PERMISSION_GRANTED

    val isDefaultDialer = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        (context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER) == true)
    } else {
        (context.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage == context.packageName)
    }
    val accessibilityEnabled = runCatching {
        val enabled = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val expected = "${context.packageName}/${com.hk.dial.telecom.CallRecordingAccessibilityService::class.java.name}"
        enabled.split(':').any { it.equals(expected, ignoreCase = true) || it.endsWith("/.telecom.CallRecordingAccessibilityService") }
    }.getOrDefault(false)

    data class P(val title: String, val ok: Boolean, val subtitle: String, val onClick: () -> Unit)
    val items = listOf(
        P("Default dialer", isDefaultDialer, if (isDefaultDialer) "Granted" else "Not set") {
            runCatching {
                val rm = context.getSystemService(android.app.role.RoleManager::class.java)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q && rm != null) {
                    context.startActivity(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER))
                } else {
                    context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                }
            }
                .onFailure { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)) } }
        },
        P("Contacts", granted(android.Manifest.permission.READ_CONTACTS) && granted(android.Manifest.permission.WRITE_CONTACTS), "Read and write contacts") {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) }
        },
        P("Phone & call log", granted(android.Manifest.permission.CALL_PHONE) && granted(android.Manifest.permission.READ_CALL_LOG), "Calls and call history") {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) }
        },
        P("Microphone", granted(android.Manifest.permission.RECORD_AUDIO), "Needed for call recording") {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) }
        },
        P("Notifications", if (android.os.Build.VERSION.SDK_INT >= 33) granted(android.Manifest.permission.POST_NOTIFICATIONS) else true, "Call and app notifications") {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${context.packageName}"))) }
        },
        P("Display over other apps", android.provider.Settings.canDrawOverlays(context), "Needed for incoming call banner overlay") {
            runCatching {
                context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        },
        P("Call recording accessibility", accessibilityEnabled, if (accessibilityEnabled) "Enabled" else "Disabled (optional, helps on some devices)") {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        },
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("Permissions", style = IosTypography.largeTitle, color = colors.content)
        }
        Spacer(Modifier.height(20.dp))
        DialText(
            "These permissions are required for the dialer to function. We don't collect data or upload it anywhere. Everything is stored only in your device.",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
        Spacer(Modifier.height(12.dp))
        GlasmioGroupedList {
            items.forEachIndexed { index, item ->
                GlasmioListRow(
                    title = item.title,
                    subtitle = item.subtitle,
                    systemName = if (item.ok) "checkmark.circle.fill" else "xmark.circle",
                    showTopSeparator = index > 0,
                    onClick = item.onClick,
                    trailing = {
                        DialText(if (item.ok) "OK" else "Check", style = IosTypography.footnote, color = if (item.ok) DialGreen else colors.secondaryContent)
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        // refresh trigger
        if (refresh < 0) DialText("", style = IosTypography.caption2, color = Color.Transparent)
    }
}

@Composable
internal fun CustomRingtonesPage(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = LocalGlassColors.current
    var items by remember { mutableStateOf<List<Pair<Long, String>>>(emptyList()) }
    var pendingRemove by remember { mutableStateOf<Pair<Long, String>?>(null) }
    val contacts by com.hk.dial.data.contacts.ContactsRepository.get(context).contacts.collectAsState(initial = emptyList())

    fun reload() {
        items = runCatching { com.hk.dial.data.contacts.ContactWriter(context).listCustomRingtones() }.getOrDefault(emptyList())
    }
    LaunchedEffect(Unit) { reload() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("Custom ringtones", style = IosTypography.largeTitle, color = colors.content)
        }
        Spacer(Modifier.height(20.dp))

        if (items.isEmpty()) {
            DialText("No contacts with a custom ringtone.", style = IosTypography.body, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp))
        } else {
            GlasmioGroupedList {
                items.forEachIndexed { index, (contactId, _) ->
                    val name = contacts.firstOrNull { it.id == contactId }?.name ?: "Contact #$contactId"
                    GlasmioListRow(
                        title = name,
                        subtitle = "Custom ringtone",
                        systemName = "music.note",
                        showTopSeparator = index > 0,
                        trailing = {
                            GlasmioButton(
                                onClick = { pendingRemove = contactId to name },
                                size = GlasmioButtonSize.Small,
                                emphasis = GlassEmphasis.Regular,
                            ) {
                                DialText("Remove", style = IosTypography.footnote, color = colors.content)
                            }
                        },
                    )
                }
            }
        }
    }

    GlasmioAlertDialog(
        visible = pendingRemove != null,
        title = "Remove custom ringtone?",
        message = pendingRemove?.second?.let { "Remove custom ringtone for $it?" },
        onDismissRequest = { pendingRemove = null },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                onClick = { pendingRemove = null },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = "Remove",
                onClick = {
                    pendingRemove?.first?.let { com.hk.dial.data.contacts.ContactWriter(context).clearCustomRingtone(it) }
                    pendingRemove = null
                    reload()
                },
                role = GlasmioAlertButtonRole.Destructive,
            ),
        ),
    )
}

@Composable
internal fun GpuCompatibilityPage(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = LocalGlassColors.current
    val enabled = com.hk.dial.ui.scale.PerfMode.enabled
    val mode = com.hk.dial.ui.scale.PerfMode.mode
    val modes = com.hk.dial.ui.scale.GpuMode.entries.map { it to it.label }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(bottom = DockClearance + 24.dp),
    ) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("GPU compatibility mode", style = IosTypography.largeTitle, color = colors.content)
        }
        Spacer(Modifier.height(20.dp))

        GlasmioGroupedList {
            GlasmioListRow(
                title = "GPU compatibility mode",
                subtitle = "Use simpler visuals for better performance",
                systemName = "speedometer",
                showTopSeparator = false,
                trailing = {
                    GlasmioSwitch(
                        checked = enabled,
                        onCheckedChange = { com.hk.dial.ui.scale.PerfMode.setEnabled(context, it) },
                    )
                },
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("Mode", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                titleContent = {
                    Column(Modifier.fillMaxWidth()) {
                        DialText("Quality level", style = IosTypography.body, color = if (enabled) colors.content else colors.tertiaryContent)
                        Spacer(Modifier.height(10.dp))
                        GlasmioSegmentedControl(
                            items = modes,
                            selected = mode,
                            onSelected = { com.hk.dial.ui.scale.PerfMode.setMode(context, it) },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        DialText(
                            when (if (enabled) mode else com.hk.dial.ui.scale.GpuMode.FULL) {
                                com.hk.dial.ui.scale.GpuMode.FULL -> "Full glass, live backdrop, blur and animations."
                                com.hk.dial.ui.scale.GpuMode.REDUCED -> "No live backdrop or progressive blur; short transitions."
                                com.hk.dial.ui.scale.GpuMode.MINIMUM -> "Opaque surfaces, no blur, no animations."
                            },
                            style = IosTypography.footnote,
                            color = colors.secondaryContent,
                        )
                    }
                },
                subtitleContent = {},
                showTopSeparator = false,
                enabled = true,
            )
        }
    }
}
