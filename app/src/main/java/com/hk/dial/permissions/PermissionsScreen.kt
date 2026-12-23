package com.hk.dial.permissions

import android.app.role.RoleManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.hk.dial.ui.components.DialText as Text
import io.github.neoruaa.glasmio.ui.GlasmioButton
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hk.dial.theme.DialGreen
import com.hk.dial.telecom.CallNotifications
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioSwitch

@Composable
fun PermissionsScreen(state: DialPermissionsState) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    var isDefaultDialer by remember { mutableStateOf(runCatching { roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)) }
    var requestPermissionsAfterRole by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableStateOf(0) }
    var showFullScreenPrompt by remember { mutableStateOf(false) }
    var fullScreenPrompted by remember { mutableStateOf(false) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        resumeTick++
    }
    val overlayGranted = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val fullScreenGranted = remember(resumeTick) { CallNotifications.canUseFullScreenIntent(context) }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefaultDialer = runCatching { roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)
        if (requestPermissionsAfterRole) {
            requestPermissionsAfterRole = false
            state.request()
        }
        // Once Dial is the dialer, ask for full-screen alerts (and explain a greyed-out toggle).
        if (isDefaultDialer && !CallNotifications.canUseFullScreenIntent(context)) {
            showFullScreenPrompt = true
        }
    }
    LaunchedEffect(isDefaultDialer, resumeTick) {
        if (isDefaultDialer && !fullScreenGranted && !fullScreenPrompted) {
            fullScreenPrompted = true
            showFullScreenPrompt = true
        }
    }
    Box(Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(28.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "Set up Dial",
                    style = IosTypography.largeTitle,
                    color = colors.content,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "A quiet dialer for your calls and contacts.",
                    style = IosTypography.subheadline,
                    color = colors.secondaryContent,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "These permissions are required for the dialer to function. We don't collect data or upload it anywhere. Everything is stored only in your device.",
                    style = IosTypography.footnote,
                    color = colors.secondaryContent,
                )
            }
            Column(
                Modifier
                    .size(56.dp)
                    .background(DialGreen.copy(alpha = 0.16f), CircleShape),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SfIcon("phone.fill", contentDescription = null, size = 26.dp, tint = DialGreen)
            }
        }

        Spacer(Modifier.height(24.dp))

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Default dialer",
                    subtitle = if (isDefaultDialer) "Dial handles your calls" else "Required to answer and manage calls here",
                    systemName = "phone.fill",
                    showTopSeparator = false,
                    trailing = {
                        SfIcon(
                            if (isDefaultDialer) "checkmark.circle.fill" else "circle",
                            contentDescription = if (isDefaultDialer) "Default" else "Not default",
                            size = 20.dp,
                            tint = if (isDefaultDialer) DialGreen else colors.tertiaryContent,
                        )
                    },
                    onClick = if (isDefaultDialer) null else ({
                        val manager = roleManager
                        if (manager != null) {
                            runCatching { roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                        }
                    }),
                )
                DialPermissions.forEachIndexed { index, permission ->
                    val granted = state.granted[permission.permission] == true
                    GlasmioListRow(
                        title = permission.title,
                        subtitle = permission.why,
                        systemName = permission.symbol,
                        showTopSeparator = true,
                        onClick = if (granted) null else ({ state.requestPermission(permission.permission) }),
                        trailing = {
                            SfIcon(
                                if (granted) "checkmark.circle.fill" else "circle",
                                contentDescription = if (granted) "Granted" else "Not granted",
                                size = 20.dp,
                                tint = if (granted) DialGreen else colors.tertiaryContent,
                            )
                        },
                    )
                }
                GlasmioListRow(
                    title = "Display over other apps",
                    subtitle = "Show incoming call banner while you use your phone.",
                    systemName = "square.on.square",
                    showTopSeparator = true,
                    trailing = {
                        SfIcon(
                            if (overlayGranted) "checkmark.circle.fill" else "circle",
                            contentDescription = if (overlayGranted) "On" else "Off",
                            size = 20.dp,
                            tint = if (overlayGranted) DialGreen else colors.tertiaryContent,
                        )
                    },
                    onClick = if (overlayGranted) null else ({
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }),
                )
                // Always shown with an explicit On/Off switch, even when already granted.
                GlasmioListRow(
                    title = "Full-screen call alerts",
                    subtitle = if (fullScreenGranted) {
                        "On · Incoming calls can appear over the lock screen."
                    } else {
                        "Off · Allow incoming calls to appear over the lock screen."
                    },
                    systemName = "bell.badge",
                    showTopSeparator = true,
                    trailing = {
                        GlasmioSwitch(
                            checked = fullScreenGranted,
                            onCheckedChange = {
                                showFullScreenPrompt = false
                                CallNotifications.openFullScreenIntentSettings(context)
                            },
                        )
                    },
                    onClick = {
                        showFullScreenPrompt = false
                        CallNotifications.openFullScreenIntentSettings(context)
                    },
                )
                if (!fullScreenGranted) {
                    GlasmioListRow(
                        title = "Toggle greyed out?",
                        subtitle = "Open App info, tap ⋮ and choose “Allow restricted settings”, then try again.",
                        systemName = "info.circle",
                        showTopSeparator = true,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        },
                    )
                }
            }
        }

        Text(
            "${state.grantedCount} of ${DialPermissions.size} granted",
            style = IosTypography.footnote,
            color = colors.secondaryContent,
            modifier = Modifier.padding(bottom = 10.dp),
        )
        GlasmioButton(
            onClick = {
                val manager = roleManager
                if (!isDefaultDialer && manager != null) {
                    requestPermissionsAfterRole = true
                    runCatching { roleLauncher.launch(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                } else {
                    state.request()
                }
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            emphasis = io.github.neoruaa.glasmio.glass.GlassEmphasis.Prominent,
            navigationSurfaceColor = DialGreen,
        ) {
            Text("Grant permissions", style = IosTypography.headline, color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Open app settings",
            color = colors.secondaryContent,
            modifier = Modifier.fillMaxWidth().clickable(onClick = state.openSettings).padding(vertical = 12.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = IosTypography.body,
        )
        Spacer(Modifier.height(8.dp))
    }

    GlasmioAlertDialog(
        visible = showFullScreenPrompt,
        title = "Full-screen call alerts",
        message = "Dial is your default dialer now. Allow full-screen alerts so incoming calls appear over the lock screen. If the toggle is greyed out, open App info, tap ⋮ and choose “Allow restricted settings”.",
        onDismissRequest = { showFullScreenPrompt = false },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                "Not now",
                onClick = { showFullScreenPrompt = false },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                "Open settings",
                onClick = {
                    showFullScreenPrompt = false
                    CallNotifications.openFullScreenIntentSettings(context)
                },
                role = GlasmioAlertButtonRole.Default,
            ),
        ),
    )
    }
}
