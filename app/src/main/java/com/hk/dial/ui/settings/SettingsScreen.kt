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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.hk.dial.R
import com.hk.dial.data.contacts.ContactAccount
import com.hk.dial.data.contacts.ContactAccounts
import com.hk.dial.data.contacts.ContactWriter
import com.hk.dial.data.update.UpdateChecker
import com.hk.dial.data.update.UpdateCheckResult
import com.hk.dial.data.update.UpdateInfo
import com.hk.dial.telecom.CallNotifications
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
import io.github.neoruaa.glasmio.ui.GlasmioSegmentedControl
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
    val contactAccounts = remember(context) { ContactAccounts.available(context) }
    var defaultAccount by remember(context) { mutableStateOf(ContactAccounts.defaultOrFirst(context)) }
    var accountMenuExpanded by remember { mutableStateOf(false) }
    var localContactCount by remember { mutableStateOf(0) }
    var showMoveConfirm by remember { mutableStateOf(false) }
    var movingContacts by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showLogs by remember { mutableStateOf(false) }
    var showPermissions by remember { mutableStateOf(false) }
    var showRingtones by remember { mutableStateOf(false) }
    var showGpuMode by remember { mutableStateOf(false) }
    var defaultWallpaper by remember { mutableStateOf(com.hk.dial.data.contacts.CallWallpaperStore.hasDefault(context)) }
    var wallpaperCropSource by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var showRemoveDefaultWallpaper by remember { mutableStateOf(false) }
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
    val pickWallpaper = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: android.net.Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                android.graphics.BitmapFactory.decodeStream(input)?.asImageBitmap()
            }
        }.onSuccess { bmp ->
            if (bmp != null) wallpaperCropSource = bmp
        }
    }
    val notificationPriority = remember(context) {
        CallNotifications.ensureChannels(context)
        CallNotifications.priorityLabel(context)
    }
    // Re-check on every resume so the row appears/disappears after the user
    // changes the full-screen intent access in system settings.
    var resumeTick by remember { mutableStateOf(0) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        resumeTick++
    }
    val canUseFullScreenIntent = remember(resumeTick) { CallNotifications.canUseFullScreenIntent(context) }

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
            .onFailure {
                android.util.Log.e("DialUpdate", "Could not open the installer for ${file.name}", it)
                Toast.makeText(context, "Could not open installer", Toast.LENGTH_SHORT).show()
            }
    }

    // Local contacts are only offered for moving while a Google account is the default.
    LaunchedEffect(defaultAccount) {
        localContactCount = if (defaultAccount.isLocal) 0 else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            ContactWriter(context).localContactCount()
        }
    }

    fun moveLocalContacts(account: ContactAccount) {
        if (movingContacts || account.isLocal) return
        movingContacts = true
        scope.launch {
            val (moved, skipped) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ContactWriter(context).moveLocalContacts(account.name.orEmpty(), account.type.orEmpty())
            }
            movingContacts = false
            localContactCount = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ContactWriter(context).localContactCount()
            }
            com.hk.dial.data.contacts.ContactsRepository.get(context).requestRefresh()
            val detail = if (skipped > 0) {
                "Moved $moved · skipped $skipped duplicate${if (skipped == 1) "" else "s"}"
            } else {
                "Moved $moved contact${if (moved == 1) "" else "s"}"
            }
            Toast.makeText(context, detail, Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = showGpuMode) { showGpuMode = false }
    BackHandler(enabled = showRingtones) { showRingtones = false }
    BackHandler(enabled = showPermissions) { showPermissions = false }
    BackHandler(enabled = showLogs) { showLogs = false }
    BackHandler(enabled = showAbout && !showLogs) { showAbout = false }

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
            DialText("Performance", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "GPU compatibility mode",
                    subtitle = if (com.hk.dial.ui.scale.PerfMode.enabled) com.hk.dial.ui.scale.PerfMode.mode.label else "Off",
                    systemName = "speedometer",
                    showTopSeparator = false,
                    onClick = { showGpuMode = true },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Contacts", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioMenu(
                    expanded = accountMenuExpanded,
                    onExpandedChange = { accountMenuExpanded = it },
                    itemCount = contactAccounts.size,
                    reserveCheckmarkSpace = true,
                    menuWidth = 300.dp,
                    anchor = { open ->
                        GlasmioListRow(
                            title = "New contacts save to",
                            systemName = "person.crop.circle.badge.plus",
                            showTopSeparator = false,
                            showDisclosure = true,
                            onClick = open,
                            trailing = {
                                // Only the email ellipsizes; the option name keeps its space.
                                DialText(
                                    defaultAccount.label,
                                    style = IosTypography.body,
                                    color = colors.secondaryContent,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 150.dp),
                                )
                            },
                        )
                    },
                ) { backdrop, close ->
                    contactAccounts.forEach { account ->
                        GlasmioMenuItem(
                            title = account.label,
                            subtitle = if (account.isLocal) "Stored on this phone" else null,
                            onClick = {
                                defaultAccount = account
                                ContactAccounts.saveDefault(context, account)
                                close()
                            },
                            checked = account.key == defaultAccount.key,
                            backdrop = backdrop,
                        )
                    }
                }
                if (!defaultAccount.isLocal && localContactCount > 0) {
                    GlasmioListRow(
                        title = "Move local contacts",
                        subtitle = "$localContactCount on this phone · duplicates are skipped",
                        systemName = "arrow.right.circle",
                        onClick = { showMoveConfirm = true },
                    )
                }
                GlasmioMenu(
                    expanded = sortMenuExpanded,
                    onExpandedChange = { sortMenuExpanded = it },
                    itemCount = 2,
                    reserveCheckmarkSpace = true,
                    anchor = { open ->
                        GlasmioListRow(
                            title = "Contact sort order",
                            detail = sortOrder.value,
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
                    onClick = { CallNotifications.openSettings(context) },
                )
                if (!canUseFullScreenIntent) {
                    GlasmioListRow(
                        title = "Full-screen call alerts",
                        subtitle = "Show incoming calls over the lock screen",
                        systemName = "phone.fill",
                        detail = "Off",
                        showTopSeparator = true,
                        onClick = { CallNotifications.openFullScreenIntentSettings(context) },
                    )
                }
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
            DialText("Ringtone", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "System ringtone",
                    subtitle = "Open system sound settings",
                    systemName = "speaker.wave.2",
                    showTopSeparator = false,
                    onClick = { runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_SOUND_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } },
                )
                GlasmioListRow(
                    title = "Custom contact ringtones",
                    subtitle = "Contacts with a custom ringtone",
                    systemName = "music.note",
                    showTopSeparator = true,
                    onClick = { showRingtones = true },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("Wallpaper", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "Default call wallpaper",
                    subtitle = if (defaultWallpaper) "Applied to contacts without custom wallpaper" else "Choose a wallpaper for calls",
                    systemName = "photo",
                    showTopSeparator = false,
                    onClick = { pickWallpaper.launch("image/*") },
                )
                if (defaultWallpaper) {
                    GlasmioListRow(
                        title = "Remove default wallpaper",
                        systemName = "trash",
                        showTopSeparator = true,
                        onClick = { showRemoveDefaultWallpaper = true },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            DialText("Permissions", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "App permissions",
                    subtitle = "Check required permissions and access",
                    systemName = "checkmark.shield",
                    showTopSeparator = false,
                    onClick = { showPermissions = true },
                )
            }

            Spacer(Modifier.height(16.dp))
            DialText("About", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
            GlasmioGroupedList {
                GlasmioListRow(
                    title = "About",
                    subtitle = "Version, credits, and licences",
                    systemName = "info.circle",
                    showTopSeparator = false,
                    onClick = { showAbout = true },
                )
                GlasmioListRow(
                    title = "Crash & logs",
                    subtitle = "Copy crash log or logcat",
                    systemName = "doc.text.magnifyingglass",
                    showTopSeparator = true,
                    onClick = { showLogs = true },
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

        AnimatedVisibility(
            visible = showLogs,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            LogsPage(onClose = { showLogs = false })
        }

        AnimatedVisibility(
            visible = showGpuMode,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            GpuCompatibilityPage(onClose = { showGpuMode = false })
        }

        AnimatedVisibility(
            visible = showRingtones,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            CustomRingtonesPage(onClose = { showRingtones = false })
        }

        AnimatedVisibility(
            visible = showPermissions,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            PermissionsPage(onClose = { showPermissions = false })
        }

        val wallpaperSource = wallpaperCropSource
        if (wallpaperSource != null) {
            val screenAspect = LocalConfiguration.current.let { it.screenWidthDp.toFloat() / it.screenHeightDp.toFloat() }
            com.hk.dial.ui.components.ImageCropScreen(
                source = wallpaperSource,
                aspectRatio = screenAspect,
                onCancel = { wallpaperCropSource = null },
                onDone = { bytes ->
                    com.hk.dial.data.contacts.CallWallpaperStore.saveDefault(context, bytes)
                    defaultWallpaper = true
                    wallpaperCropSource = null
                },
            )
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
        visible = showMoveConfirm,
        title = "Move local contacts?",
        message = "$localContactCount contact${if (localContactCount == 1) "" else "s"} stored only on this phone will be moved to ${defaultAccount.label}. Contacts already in that account with the same number are skipped.",
        onDismissRequest = { showMoveConfirm = false },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                onClick = { showMoveConfirm = false },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = "Move",
                onClick = {
                    showMoveConfirm = false
                    moveLocalContacts(defaultAccount)
                },
                role = GlasmioAlertButtonRole.Default,
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = showRemoveDefaultWallpaper,
        title = "Remove default wallpaper?",
        message = "This will remove the default call wallpaper. Contacts with custom wallpapers will keep them.",
        onDismissRequest = { showRemoveDefaultWallpaper = false },
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                onClick = { showRemoveDefaultWallpaper = false },
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = "Remove",
                onClick = {
                    com.hk.dial.data.contacts.CallWallpaperStore.removeDefault(context)
                    defaultWallpaper = false
                    showRemoveDefaultWallpaper = false
                },
                role = GlasmioAlertButtonRole.Destructive,
            ),
        ),
    )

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
                detail = "HK-178",
                systemName = "link",
                showTopSeparator = false,
                onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Hk-178")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
            )
            GlasmioListRow(
                title = "Built with",
                subtitle = "Kotlin, Jetpack Compose, and Glasmio",
                systemName = "hammer",
            )
        }

        Spacer(Modifier.height(16.dp))
        DialText("Source code", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "GitHub",
                subtitle = "github.com/Hk-178/dial",
                systemName = "chevron.left.forwardslash.chevron.right",
                showTopSeparator = false,
                onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://github.com/Hk-178/dial")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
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
        fitContent = true,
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
                        style = IosTypography.title1,
                        color = colors.content,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                    DialText(
                        "Current version: ${state.current}",
                        style = IosTypography.footnote,
                        color = colors.secondaryContent,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(16.dp))
                    DialText("Release notes", style = IosTypography.subheadline, color = colors.content)
                    Spacer(Modifier.height(8.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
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

/**
 * Checks for an update when the app opens (only when auto-check is on) and
 * shows the same update sheet Settings uses. Dismissing it leaves the app as-is.
 */
@Composable
fun AutoUpdatePrompt() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Idle) }
    var downloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableStateOf(0f) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        if (!UpdateChecker.autoCheckEnabled(context)) return@LaunchedEffect
        when (val result = UpdateChecker.checkForUpdates(context)) {
            is UpdateCheckResult.UpdateAvailable ->
                state = UpdateState.Available(result.info, UpdateChecker.currentVersionName(context))
            else -> Unit
        }
    }

    if (state is UpdateState.Available) {
        UpdateSheet(
            state = state,
            downloading = downloading,
            downloadProgress = downloadProgress,
            downloadedApk = downloadedApk,
            onDismiss = { if (!downloading) state = UpdateState.Idle },
            onDownload = { info ->
                val url = info.downloadUrl
                if (url.isNullOrBlank()) {
                    Toast.makeText(context, "No APK found in this release", Toast.LENGTH_SHORT).show()
                    return@UpdateSheet
                }
                if (downloading) return@UpdateSheet
                downloading = true
                downloadProgress = 0f
                downloadedApk = null
                scope.launch {
                    val result = runCatching {
                        UpdateChecker.downloadUpdateApk(context, url, info.latestVersion) { downloadProgress = it }
                    }
                    downloading = false
                    result.onSuccess { downloadedApk = it }
                        .onFailure { Toast.makeText(context, it.message ?: "Download failed", Toast.LENGTH_SHORT).show() }
                }
            },
            onInstall = { file ->
                if (!UpdateChecker.canInstallPackages(context)) {
                    Toast.makeText(context, "Allow Dial to install apps from this source", Toast.LENGTH_LONG).show()
                    UpdateChecker.openInstallPermissionSettings(context)
                } else {
                    runCatching { UpdateChecker.installApk(context, file) }
                        .onFailure {
                            android.util.Log.e("DialUpdate", "Could not open the installer for ${file.name}", it)
                            Toast.makeText(context, "Could not open installer", Toast.LENGTH_SHORT).show()
                        }
                }
            },
        )
    }
}

/** Small markdown subset used by GitHub release notes: headings, lists, quotes and bold. */
@Composable
private fun ReleaseNotesText(markdown: String) {
    val colors = LocalGlassColors.current
    val lines = markdown.replace("\r\n", "\n").split('\n')
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.forEach { raw ->
            val line = raw.trimEnd()
            val trimmed = line.trimStart()
            when {
                line.isBlank() -> Spacer(Modifier.height(2.dp))
                line.startsWith("# ") -> DialText(
                    inlineMarkdown(line.removePrefix("# ").trim()),
                    style = IosTypography.title2,
                    color = colors.content,
                )
                line.startsWith("## ") -> DialText(
                    inlineMarkdown(line.removePrefix("## ").trim()),
                    style = IosTypography.headline,
                    color = colors.content,
                )
                line.startsWith("### ") -> DialText(
                    inlineMarkdown(line.removePrefix("### ").trim()),
                    style = IosTypography.subheadline.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.content,
                )
                trimmed.startsWith(">") -> {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 2.dp),
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors.secondaryContent.copy(alpha = 0.6f)),
                        )
                        Spacer(Modifier.width(10.dp))
                        DialText(
                            inlineMarkdown(trimmed.removePrefix(">").trim()),
                            style = IosTypography.body,
                            color = colors.secondaryContent,
                        )
                    }
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    val body = trimmed.removePrefix("- ").removePrefix("* ").trim()
                    Row(Modifier.fillMaxWidth()) {
                        DialText("•", style = IosTypography.body, color = colors.secondaryContent)
                        Spacer(Modifier.width(8.dp))
                        DialText(inlineMarkdown(body), style = IosTypography.body, color = colors.secondaryContent)
                    }
                }
                else -> DialText(
                    inlineMarkdown(line),
                    style = IosTypography.body,
                    color = colors.secondaryContent,
                )
            }
        }
    }
}

/** Renders `**bold**` spans and leaves the rest of the text as-is. */
private fun inlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { index, part ->
        if (index % 2 == 1) {
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(part) }
        } else {
            append(part)
        }
    }
}

@Composable
private fun LogsPage(onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val colors = LocalGlassColors.current
    var crashLog by remember { mutableStateOf(com.hk.dial.data.logs.CrashLogStore.read(context)) }
    var logcat by remember { mutableStateOf("Tap \"Load logcat\" to fetch recent logs.") }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun copy(text: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
        Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
    }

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
            DialText("Crash & logs", style = IosTypography.largeTitle, color = colors.content)
        }

        Spacer(Modifier.height(20.dp))
        DialText("Crash log", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = "Copy crash log",
                subtitle = if (crashLog.isBlank()) "No crash recorded" else "Last crash saved",
                systemName = "doc.on.doc",
                showTopSeparator = false,
                onClick = { copy(crashLog.ifBlank { "No crash recorded." }, "Crash log") },
            )
            GlasmioListRow(
                title = "Clear crash log",
                systemName = "trash",
                showTopSeparator = true,
                onClick = {
                    com.hk.dial.data.logs.CrashLogStore.clear(context)
                    crashLog = ""
                    Toast.makeText(context, "Crash log cleared", Toast.LENGTH_SHORT).show()
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        TextBox(text = crashLog.ifBlank { "No crash recorded." })

        Spacer(Modifier.height(20.dp))
        DialText("Logcat", style = IosTypography.footnote, color = colors.secondaryContent, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        GlasmioGroupedList {
            GlasmioListRow(
                title = if (loading) "Loading logcat..." else "Load logcat",
                subtitle = "Recent device logs",
                systemName = "arrow.clockwise",
                showTopSeparator = false,
                onClick = {
                    if (loading) return@GlasmioListRow
                    loading = true
                    scope.launch {
                        logcat = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            com.hk.dial.data.logs.CrashLogStore.readLogcat()
                        }
                        loading = false
                    }
                },
            )
            GlasmioListRow(
                title = "Copy logcat",
                systemName = "doc.on.doc",
                showTopSeparator = true,
                onClick = { copy(logcat, "Logcat") },
            )
        }

        Spacer(Modifier.height(12.dp))
        TextBox(text = logcat)
    }
}

@Composable
private fun TextBox(text: String) {
    val colors = LocalGlassColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.container.copy(alpha = 0.35f))
            .padding(12.dp),
    ) {
        DialText(
            text = text,
            style = IosTypography.footnote,
            color = colors.secondaryContent,
        )
    }
}

@Composable
private fun PermissionsPage(onClose: () -> Unit) {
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
private fun CustomRingtonesPage(onClose: () -> Unit) {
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
private fun GpuCompatibilityPage(onClose: () -> Unit) {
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
