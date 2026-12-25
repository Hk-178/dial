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



/** Small markdown subset used by GitHub release notes: headings, lists, quotes and bold. */
