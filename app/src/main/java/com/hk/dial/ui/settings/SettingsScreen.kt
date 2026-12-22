package com.hk.dial.ui.settings

import android.content.Context
import android.app.role.RoleManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hk.dial.R
import com.hk.dial.data.update.UpdateChecker
import com.hk.dial.data.update.UpdateCheckResult
import com.hk.dial.data.update.UpdateInfo
import com.hk.dial.telecom.IncomingCallNotification
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.calls.DockClearance
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.glass.GlassSurface
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import io.github.neoruaa.glasmio.ui.GlasmioBottomSheet
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioButtonSize
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioIconButton
import io.github.neoruaa.glasmio.ui.GlasmioListRow
import io.github.neoruaa.glasmio.ui.GlasmioMenu
import io.github.neoruaa.glasmio.ui.GlasmioMenuItem
import io.github.neoruaa.glasmio.ui.GlasmioProgressView
import io.github.neoruaa.glasmio.ui.GlasmioSwitch
import kotlinx.coroutines.launch
import java.io.File

private const val PREFS = "dial_settings"

private sealed class UpdateState {
    data object Idle : UpdateState()
    data object Checking : UpdateState()
    data class UpToDate(val current: String) : UpdateState()
    data class Available(val info: UpdateInfo, val current: String) : UpdateState()
    data class Error(val message: String) : UpdateState()
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()
    val keypadTones = remember { mutableStateOf(prefs.getBoolean("keypad_tones", true)) }
    val haptics = remember { mutableStateOf(prefs.getBoolean("haptics", true)) }
    val autoRecord = remember { mutableStateOf(prefs.getBoolean("auto_record_calls", false)) }
    val autoCheckUpdates = remember { mutableStateOf(UpdateChecker.autoCheckEnabled(context)) }
    val sortOrder = remember { mutableStateOf(prefs.getString("sort_order", "First name") ?: "First name") }
    val nameFormat = remember { mutableStateOf(prefs.getString("name_format", "First name first") ?: "First name first") }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var formatMenuExpanded by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showUpdateSheet by remember { mutableStateOf(false) }
    var updateState by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var updateAlert by remember { mutableStateOf<String?>(null) }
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

    fun checkForUpdates() {
        downloadedApk = null
        downloadProgress = 0f
        downloading = false
        updateState = UpdateState.Checking
        showUpdateSheet = false
        scope.launch {
            when (val result = UpdateChecker.checkForUpdates(context)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    updateState = UpdateState.Available(result.info, UpdateChecker.currentVersionName(context))
                    showUpdateSheet = true
                }
                is UpdateCheckResult.UpToDate -> {
                    updateState = UpdateState.UpToDate(result.currentVersion)
                    updateAlert = "Dial ${result.currentVersion} is up to date."
                }
                is UpdateCheckResult.Failed -> {
                    updateState = UpdateState.Error(result.message)
                    updateAlert = result.message
                }
            }
        }
    }

    fun startDownload(info: UpdateInfo) {
        val url = info.downloadUrl
        if (url.isNullOrBlank()) {
            Toast.makeText(context, "No APK found in this release", Toast.LENGTH_SHORT).show()
            return
        }
        if (downloading) return
        downloading = true
        downloadProgress = 0f
        downloadedApk = null
        scope.launch {
            val result = runCatching {
                UpdateChecker.downloadUpdateApk(context, url, info.latestVersion) { progress ->
                    downloadProgress = progress
                }
            }
            downloading = false
            result.onSuccess { file ->
                downloadedApk = file
                downloadProgress = 1f
                Toast.makeText(context, "Downloaded to Downloads", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, it.message ?: "Download failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun installApk(file: File) {
        if (!UpdateChecker.canInstallPackages(context)) {
            Toast.makeText(context, "Allow Dial to install apps from this source", Toast.LENGTH_LONG).show()
            UpdateChecker.openInstallPermissionSettings(context)
            return
        }
        runCatching { UpdateChecker.installApk(context, file) }
            .onFailure { Toast.makeText(context, "Could not open installer", Toast.LENGTH_SHORT).show() }
    }

    BackHandler(enabled = showAbout) { showAbout = false }

    Box(Modifier.fillMaxSize()) {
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
                GlasmioListRow(
                    title = "Auto record calls",
                    subtitle = "Start recording when a call connects",
                    systemName = "record.circle",
                    showTopSeparator = true,
                    trailing = {
                        GlasmioSwitch(checked = autoRecord.value, onCheckedChange = {
                            autoRecord.value = it
                            prefs.edit().putBoolean("auto_record_calls", it).apply()
                        })
                    },
                )
                GlasmioListRow(
                    title = "Call recording access",
                    subtitle = "Enable Dial accessibility for better recording",
                    systemName = "mic.fill",
                    showTopSeparator = true,
                    onClick = {
                        runCatching {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Updates", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Auto-check for updates",
                    subtitle = "Check GitHub releases when opening settings",
                    showTopSeparator = false,
                    trailing = {
                        GlasmioSwitch(checked = autoCheckUpdates.value, onCheckedChange = {
                            autoCheckUpdates.value = it
                            UpdateChecker.setAutoCheck(context, it)
                        })
                    },
                )
                GlasmioListRow(
                    title = "Check for updates",
                    subtitle = "See the latest release on GitHub",
                    systemName = "arrow.down.circle",
                    showTopSeparator = true,
                    onClick = { checkForUpdates() },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("About", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "About",
                    subtitle = "Version, credits, and licences",
                    showTopSeparator = false,
                    onClick = { showAbout = true },
                )
            }
        }

        AnimatedVisibility(
            visible = showAbout,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            AboutPage(onClose = { showAbout = false })
        }
    }

    if (showUpdateSheet) {
        UpdateSheet(
            state = updateState,
            downloading = downloading,
            downloadProgress = downloadProgress,
            downloadedApk = downloadedApk,
            onDismiss = { if (!downloading) showUpdateSheet = false },
            onDownload = { release -> startDownload(release) },
            onInstall = { file -> installApk(file) },
        )
    }

    GlasmioAlertDialog(
        visible = updateAlert != null,
        title = "Updates",
        message = updateAlert,
        onDismissRequest = { updateAlert = null },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "OK",
                onClick = { updateAlert = null },
                role = GlasmioAlertButtonRole.Cancel,
            )
        ),
    )

    LaunchedEffect(Unit) {
        if (UpdateChecker.autoCheckEnabled(context)) {
            // Silent check; only surface sheet when an update exists.
            when (val result = UpdateChecker.checkForUpdates(context)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    updateState = UpdateState.Available(result.info, UpdateChecker.currentVersionName(context))
                    downloadedApk = null
                    downloadProgress = 0f
                    downloading = false
                    showUpdateSheet = true
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun AboutPage(onClose: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val version = remember { UpdateChecker.currentVersionName(context) }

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
            GlasmioIconButton(onClick = onClose) {
                SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
            }
            Spacer(Modifier.width(12.dp))
            DialText("About", style = IosTypography.largeTitle, color = colors.content)
        }

        Spacer(Modifier.height(28.dp))
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val iconBitmap = remember(context) {
                runCatching {
                    val d = context.packageManager.getApplicationIcon(context.packageName)
                    val size = 256
                    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
                    val canvas = android.graphics.Canvas(bmp)
                    d.setBounds(0, 0, size, size)
                    d.draw(canvas)
                    bmp.asImageBitmap()
                }.getOrNull()
            }
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = "Dial app icon",
                    modifier = Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)),
                )
            } else {
                Box(
                    Modifier.size(96.dp).clip(RoundedCornerShape(24.dp)).background(DialGreen.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("phone.fill", contentDescription = null, size = 40.dp, tint = DialGreen)
                }
            }
            Spacer(Modifier.height(14.dp))
            DialText("Dial", style = IosTypography.title2, color = colors.content)
            Spacer(Modifier.height(4.dp))
            DialText("Version $version", style = IosTypography.subheadline, color = colors.secondaryContent)

        }

        Spacer(Modifier.height(24.dp))
        DialText("Credits", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Made by",
                detail = "HK",
                showTopSeparator = false,
            )
            GlasmioListRow(
                title = "Built with",
                subtitle = "Kotlin, Jetpack Compose, and Glasmio",
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("Open source licences", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Glasmio",
                subtitle = "github.com/neoruaa/Glasmio · Apache-2.0",
                showTopSeparator = false,
            )
            GlasmioListRow(
                title = "Jetpack Compose",
                subtitle = "Android Open Source Project · Apache-2.0",
            )
            GlasmioListRow(
                title = "SF Symbols",
                subtitle = "Apple SF Symbols assets bundled by Glasmio",
            )
        }
    }
}

@Composable
private fun UpdateSheet(
    state: UpdateState,
    downloading: Boolean,
    downloadProgress: Float,
    downloadedApk: File?,
    onDismiss: () -> Unit,
    onDownload: (UpdateInfo) -> Unit,
    onInstall: (File) -> Unit,
) {
    val colors = LocalGlassColors.current
    val updateInfo = (state as? UpdateState.Available)?.info

    GlasmioBottomSheet(
        onDismissRequest = onDismiss,
        skipPartiallyExpanded = false,
        title = when (state) {
            is UpdateState.Checking -> "Checking for updates"
            is UpdateState.UpToDate -> "You're up to date"
            is UpdateState.Available -> "Update available"
            is UpdateState.Error -> "Update check failed"
            is UpdateState.Idle -> "Updates"
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            when (state) {
                is UpdateState.Checking -> {
                    DialText("Checking GitHub releases...", style = IosTypography.body, color = colors.secondaryContent)
                    Spacer(Modifier.height(18.dp))
                }
                is UpdateState.UpToDate -> {
                    DialText(
                        "Dial ${state.current} is the latest version.",
                        style = IosTypography.body,
                        color = colors.secondaryContent,
                    )
                    Spacer(Modifier.height(18.dp))
                }
                is UpdateState.Error -> {
                    DialText(state.message, style = IosTypography.body, color = colors.secondaryContent)
                    Spacer(Modifier.height(18.dp))
                }
                is UpdateState.Available -> {
                    DialText(
                        "Dial ${state.info.latestVersion}",
                        style = IosTypography.headline,
                        color = colors.content,
                    )
                    Spacer(Modifier.height(4.dp))
                    DialText(
                        "Current version: ${state.current}",
                        style = IosTypography.footnote,
                        color = colors.secondaryContent,
                    )
                    Spacer(Modifier.height(12.dp))
                    DialText("Release notes", style = IosTypography.subheadline, color = colors.content)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.container.copy(alpha = 0.35f))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp),
                    ) {
                        ReleaseNotesText(state.info.releaseNotes)
                    }
                    Spacer(Modifier.height(16.dp))
                    AnimatedVisibility(visible = downloading || downloadedApk != null) {
                        Column(Modifier.fillMaxWidth()) {
                            GlasmioProgressView(
                                progress = downloadProgress,
                                modifier = Modifier.fillMaxWidth(),
                                animated = false,
                                progressTintColor = DialGreen,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }
                is UpdateState.Idle -> {
                    Spacer(Modifier.height(8.dp))
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlasmioButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    size = GlasmioButtonSize.Large,
                    emphasis = GlassEmphasis.Regular,
                    enabled = !downloading,
                ) {
                    DialText("Cancel", style = IosTypography.headline, color = colors.content)
                }
                if (state is UpdateState.Available) {
                    val apk = downloadedApk
                    if (apk != null) {
                        GlasmioButton(
                            onClick = { onInstall(apk) },
                            modifier = Modifier.weight(1f),
                            size = GlasmioButtonSize.Large,
                            emphasis = GlassEmphasis.Prominent,
                            navigationSurfaceColor = DialGreen,
                        ) {
                            DialText("Install", style = IosTypography.headline, color = Color.White)
                        }
                    } else {
                        GlasmioButton(
                            onClick = { updateInfo?.let(onDownload) },
                            modifier = Modifier.weight(1f),
                            size = GlasmioButtonSize.Large,
                            emphasis = GlassEmphasis.Prominent,
                            navigationSurfaceColor = DialGreen,
                            enabled = !downloading && updateInfo?.downloadUrl != null,
                        ) {
                            DialText(
                                if (downloading) "Downloading..." else "Download",
                                style = IosTypography.headline,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseNotesText(markdown: String) {
    val colors = LocalGlassColors.current
    val lines = markdown.replace("\r\n", "\n").split('\n')
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { raw ->
            val line = raw.trimEnd()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("# ") -> DialText(
                    line.removePrefix("# ").trim(),
                    style = IosTypography.headline,
                    color = colors.content,
                )
                line.startsWith("## ") -> DialText(
                    line.removePrefix("## ").trim(),
                    style = IosTypography.headline,
                    color = colors.content,
                )
                line.startsWith("### ") -> DialText(
                    line.removePrefix("### ").trim(),
                    style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.content,
                )
                line.trimStart().startsWith("- ") || line.trimStart().startsWith("* ") -> {
                    val body = line.trimStart().removePrefix("- ").removePrefix("* ").trim()
                    Row(Modifier.fillMaxWidth()) {
                        DialText("•", style = IosTypography.body, color = colors.secondaryContent)
                        Spacer(Modifier.width(8.dp))
                        DialText(body.replace("**", ""), style = IosTypography.body, color = colors.secondaryContent)
                    }
                }
                else -> DialText(
                    line.replace("**", ""),
                    style = IosTypography.body,
                    color = colors.secondaryContent,
                )
            }
        }
    }
}
