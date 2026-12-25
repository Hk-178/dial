package com.hk.dial.permissions

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hk.dial.telecom.CallNotifications
import com.hk.dial.theme.DialGreen
import com.hk.dial.ui.components.DialText
import io.github.neoruaa.glasmio.core.IosTypography
import io.github.neoruaa.glasmio.core.LocalGlassColors
import io.github.neoruaa.glasmio.glass.GlassEmphasis
import io.github.neoruaa.glasmio.icons.SfIcon
import io.github.neoruaa.glasmio.ui.GlasmioButton
import io.github.neoruaa.glasmio.ui.GlasmioGroupedList
import io.github.neoruaa.glasmio.ui.GlasmioListRow

private enum class SetupKind { DEFAULT_DIALER, RUNTIME, OVERLAY, FULL_SCREEN, ACCESSIBILITY }

private data class SetupItem(
    val id: String,
    val title: String,
    val why: String,
    val required: Boolean,
    val symbol: String,
    val kind: SetupKind,
    val permission: String? = null,
)

private fun setupItems(): List<SetupItem> = buildList {
    add(SetupItem("default_dialer", "Default phone app", "Set Dial as the default phone app to place and receive calls.", required = true, symbol = "phone.fill", kind = SetupKind.DEFAULT_DIALER))
    add(SetupItem("contacts", "Contacts", "Show and manage your contacts.", required = true, symbol = "person.crop.circle", kind = SetupKind.RUNTIME, permission = Manifest.permission.READ_CONTACTS))
    add(SetupItem("contacts_write", "Edit contacts", "Add, edit, and save contacts.", required = true, symbol = "person.crop.circle.badge.plus", kind = SetupKind.RUNTIME, permission = Manifest.permission.WRITE_CONTACTS))
    add(SetupItem("call_log", "Call history", "Show your recent calls.", required = true, symbol = "clock.arrow.circlepath", kind = SetupKind.RUNTIME, permission = Manifest.permission.READ_CALL_LOG))
    add(SetupItem("call_log_write", "Manage call history", "Delete entries from your call history.", required = true, symbol = "trash", kind = SetupKind.RUNTIME, permission = Manifest.permission.WRITE_CALL_LOG))
    add(SetupItem("phone", "Phone", "Place calls from Dial.", required = true, symbol = "phone", kind = SetupKind.RUNTIME, permission = Manifest.permission.CALL_PHONE))
    add(SetupItem("phone_state", "Phone state", "Read SIM and call state.", required = true, symbol = "simcard", kind = SetupKind.RUNTIME, permission = Manifest.permission.READ_PHONE_STATE))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(SetupItem("notifications", "Notifications", "Show call and missed-call notifications.", required = true, symbol = "bell.badge", kind = SetupKind.RUNTIME, permission = Manifest.permission.POST_NOTIFICATIONS))
    }
    add(SetupItem("overlay", "Display over other apps", "Show the incoming call banner over other apps.", required = true, symbol = "square.on.square", kind = SetupKind.OVERLAY))
    add(SetupItem("full_screen", "Full-screen call alerts", "Show incoming calls on the lock screen.", required = true, symbol = "bell.badge.fill", kind = SetupKind.FULL_SCREEN))
    add(SetupItem("mic", "Microphone", "Record calls only when you tap Record.", required = false, symbol = "mic", kind = SetupKind.RUNTIME, permission = Manifest.permission.RECORD_AUDIO))
    val storagePerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    add(SetupItem("storage", "Media & storage", "Save and play your call recordings on this device.", required = false, symbol = "folder", kind = SetupKind.RUNTIME, permission = storagePerm))
    add(SetupItem("accessibility", "Call recording accessibility", "Used only for call recording. It can see on-screen content; Dial uses it to help capture call audio on some devices.", required = false, symbol = "accessibility", kind = SetupKind.ACCESSIBILITY))
}

private fun isGranted(context: Context, item: SetupItem): Boolean = when (item.kind) {
    SetupKind.DEFAULT_DIALER -> {
        val rm = context.getSystemService(RoleManager::class.java)
        runCatching { rm?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)
    }
    SetupKind.RUNTIME -> item.permission?.let {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    } ?: true
    SetupKind.OVERLAY -> Settings.canDrawOverlays(context)
    SetupKind.FULL_SCREEN -> CallNotifications.canUseFullScreenIntent(context)
    SetupKind.ACCESSIBILITY -> isDialAccessibilityEnabled(context)
}

@Composable
fun SetupScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalGlassColors.current
    val activity = context as? Activity
    val items = remember { setupItems() }
    val showRestrictedPage = remember { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU }
    val pageCount = if (showRestrictedPage) 3 else 2
    var page by remember { mutableIntStateOf(0) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }

    // Recompute on resume.
    val grantedMap = remember(resumeTick) { items.associate { it.id to isGranted(context, it) } }
    val requiredDone = items.filter { it.required }.all { grantedMap[it.id] == true }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        resumeTick++
    }
    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        resumeTick++
    }

    fun requestItem(item: SetupItem) {
        when (item.kind) {
            SetupKind.DEFAULT_DIALER -> {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null) {
                    runCatching { roleLauncher.launch(rm.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                        .onFailure { openAppDetailsSettings(context) }
                } else {
                    openAppDetailsSettings(context)
                }
            }
            SetupKind.RUNTIME -> {
                val perm = item.permission ?: return
                if (context.checkSelfPermission(perm) != PackageManager.PERMISSION_GRANTED) {
                    permissionLauncher.launch(arrayOf(perm))
                }
            }
            SetupKind.OVERLAY -> try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } catch (_: Throwable) {
            }
            SetupKind.FULL_SCREEN -> CallNotifications.openFullScreenIntentSettings(context)
            SetupKind.ACCESSIBILITY -> openAccessibilityServiceSettings(context)
        }
    }

    val actualPage = if (!showRestrictedPage && page >= 2) 2 else page
    // Map visible page index to logical page: 0=restricted (if shown), 1=info, 2=permissions
    val logicalPage = if (showRestrictedPage) actualPage else actualPage + 1

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Spacer(Modifier.height(20.dp))
        SetupHeader(logicalPage = logicalPage, pageCount = pageCount, showBack = logicalPage == 2, onBack = { if (page > 0) page-- })

        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            when (logicalPage) {
                0 -> RestrictedSettingsPage(onOpenAppInfo = { openAppDetailsSettings(context) })
                1 -> PermissionsInfoPage(items = items)
                2 -> PermissionsGrantPage(items = items, grantedMap = grantedMap, onRequest = ::requestItem)
            }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlasmioButton(
                onClick = { activity?.finish() },
                modifier = Modifier.weight(1f).height(52.dp),
                emphasis = GlassEmphasis.Regular,
            ) {
                DialText("Cancel", style = IosTypography.headline, color = colors.content)
            }
            val isLast = logicalPage == 2
            GlasmioButton(
                onClick = {
                    if (isLast) {
                        if (requiredDone) {
                            SetupStore.markCompleted(context)
                            onFinished()
                        }
                    } else {
                        page++
                    }
                },
                modifier = Modifier.weight(1f).height(52.dp),
                emphasis = GlassEmphasis.Prominent,
                navigationSurfaceColor = if (!isLast || requiredDone) DialGreen else Color(0xFF3A3A3C),
            ) {
                DialText(
                    if (isLast) "Finish" else "Next",
                    style = IosTypography.headline,
                    color = if (!isLast || requiredDone) Color.White else Color.White.copy(alpha = 0.45f),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SetupHeader(logicalPage: Int, pageCount: Int, showBack: Boolean, onBack: () -> Unit) {
    val colors = LocalGlassColors.current
    val step = if (pageCount == 3) logicalPage + 1 else logicalPage // 1-based display
    val total = pageCount
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            if (showBack) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onBack),
                    contentAlignment = Alignment.Center,
                ) {
                    SfIcon("chevron.left", contentDescription = "Back", size = 18.dp, tint = colors.content)
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            DialText(
                when (logicalPage) {
                    0 -> "Before you start"
                    1 -> "What Dial needs"
                    else -> "Permissions"
                },
                style = IosTypography.title2,
                color = colors.content,
                fontWeight = FontWeight.SemiBold,
            )
            DialText("Step $step of $total", style = IosTypography.footnote, color = colors.secondaryContent)
        }
    }
}

@Composable
private fun RestrictedSettingsPage(onOpenAppInfo: () -> Unit) {
    val colors = LocalGlassColors.current
    DialText(
        "On Android 13 and later, apps installed outside the Play Store may have restricted settings. If setting Dial as default is blocked, allow restricted settings first.",
        style = IosTypography.subheadline,
        color = colors.secondaryContent,
    )
    Spacer(Modifier.height(20.dp))

    SetupStepIllustration(
        number = 1,
        title = "Set as default",
        detail = "Tap \"Set as default\" once. If it opens normally, you're done with this step.",
    ) { StepIllustrationDefaultDialer() }
    Spacer(Modifier.height(12.dp))
    SetupStepIllustration(
        number = 2,
        title = "Allow restricted settings",
        detail = "If blocked, open App info, tap the ⋮ menu, then tap \"Allow restricted settings\".",
    ) { StepIllustrationAppInfoMenu() }
    Spacer(Modifier.height(12.dp))
    SetupStepIllustration(
        number = 3,
        title = "Try again",
        detail = "Return to Dial and tap \"Set as default\" again.",
    ) { StepIllustrationTryAgain() }

    Spacer(Modifier.height(20.dp))
    GlasmioButton(
        onClick = onOpenAppInfo,
        modifier = Modifier.fillMaxWidth().height(48.dp),
        emphasis = GlassEmphasis.Regular,
    ) {
        SfIcon("info.circle", contentDescription = null, size = 18.dp, tint = colors.content)
        Spacer(Modifier.width(8.dp))
        DialText("Open App info", style = IosTypography.headline, color = colors.content)
    }
    Spacer(Modifier.height(8.dp))
    DialText(
        "The ⋮ menu appears in App info. This is only needed on some Android 13+ devices.",
        style = IosTypography.footnote,
        color = colors.tertiaryContent,
    )
}

@Composable
private fun SetupStepIllustration(number: Int, title: String, detail: String, illustration: @Composable () -> Unit) {
    val colors = LocalGlassColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(28.dp).background(DialGreen.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            DialText("$number", style = IosTypography.footnote, color = DialGreen, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            DialText(title, style = IosTypography.headline, color = colors.content, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            DialText(detail, style = IosTypography.footnote, color = colors.secondaryContent)
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.04f))
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                illustration()
            }
        }
    }
}

@Composable
private fun StepIllustrationDefaultDialer() {
    val colors = LocalGlassColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        PhoneFrame {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SfIcon("phone.fill", contentDescription = null, size = 20.dp, tint = DialGreen)
                    Spacer(Modifier.height(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(8.dp)).background(DialGreen).padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        DialText("Set as default", style = IosTypography.caption2, color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        SfIcon("hand.tap.fill", contentDescription = null, size = 22.dp, tint = colors.secondaryContent)
    }
}

@Composable
private fun StepIllustrationAppInfoMenu() {
    val colors = LocalGlassColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        PhoneFrame {
            Column(Modifier.fillMaxSize().padding(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    DialText("App info", style = IosTypography.caption2, color = colors.content, fontWeight = FontWeight.SemiBold)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        repeat(3) { Box(Modifier.size(3.dp).background(colors.content, CircleShape)) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.12f)).padding(6.dp)
                ) {
                    DialText("Allow restricted settings", style = IosTypography.caption2, color = colors.content)
                }
            }
        }
        SfIcon("arrow.right", contentDescription = null, size = 18.dp, tint = colors.secondaryContent)
        DialText("⋮", style = IosTypography.title3, color = colors.content)
    }
}

@Composable
private fun StepIllustrationTryAgain() {
    val colors = LocalGlassColors.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
            SfIcon("chevron.left", contentDescription = null, size = 16.dp, tint = colors.content)
        }
        SfIcon("arrow.right", contentDescription = null, size = 16.dp, tint = colors.secondaryContent)
        PhoneFrame {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    SfIcon("checkmark.circle.fill", contentDescription = null, size = 20.dp, tint = DialGreen)
                    Spacer(Modifier.height(6.dp))
                    DialText("Default set", style = IosTypography.caption2, color = colors.content)
                }
            }
        }
    }
}

@Composable
private fun PhoneFrame(content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(width = 72.dp, height = 84.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(12.dp))
            .padding(4.dp)
    ) {
        Box(Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)).background(Color(0xFF1C1C1E))) {
            content()
        }
    }
}

@Composable
private fun PermissionsInfoPage(items: List<SetupItem>) {
    val colors = LocalGlassColors.current
    DialText(
        "Dial asks for these permissions to work as your phone app. Nothing is uploaded; data stays on your device.",
        style = IosTypography.subheadline,
        color = colors.secondaryContent,
    )
    Spacer(Modifier.height(16.dp))
    GlasmioGroupedList {
        items.forEachIndexed { index, item ->
            GlasmioListRow(
                title = item.title,
                subtitle = item.why,
                systemName = item.symbol,
                showTopSeparator = index != 0,
                trailing = { RequiredBadge(required = item.required) },
            )
        }
    }
}

@Composable
private fun RequiredBadge(required: Boolean) {
    val bg = if (required) DialGreen.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.08f)
    val fg = if (required) DialGreen else Color.White.copy(alpha = 0.65f)
    Box(
        Modifier.clip(RoundedCornerShape(999.dp)).background(bg).padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        DialText(
            if (required) "Required" else "Optional",
            style = IosTypography.caption2,
            color = fg,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun PermissionsGrantPage(
    items: List<SetupItem>,
    grantedMap: Map<String, Boolean>,
    onRequest: (SetupItem) -> Unit,
) {
    val colors = LocalGlassColors.current
    val context = LocalContext.current
    val requiredRemaining = items.count { it.required && grantedMap[it.id] != true }
    DialText(
        if (requiredRemaining == 0) "All required permissions are ready. Optional items can be skipped."
        else "$requiredRemaining required item${if (requiredRemaining == 1) "" else "s"} left. Optional items can be skipped.",
        style = IosTypography.subheadline,
        color = if (requiredRemaining == 0) DialGreen else colors.secondaryContent,
    )
    Spacer(Modifier.height(16.dp))
    GlasmioGroupedList {
        items.forEachIndexed { index, item ->
            val granted = grantedMap[item.id] == true
            GlasmioListRow(
                title = item.title,
                subtitle = when {
                    granted -> "Allowed"
                    item.required -> "Required"
                    else -> "Optional"
                },
                systemName = item.symbol,
                showTopSeparator = index != 0,
                onClick = { onRequest(item) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DialText(
                            if (granted) "Done" else "Allow",
                            style = IosTypography.subheadline,
                            color = if (granted) DialGreen else colors.secondaryContent,
                            fontWeight = if (granted) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        Spacer(Modifier.width(8.dp))
                        SfIcon(
                            if (granted) "checkmark.circle.fill" else "circle",
                            contentDescription = if (granted) "Granted" else "Not granted",
                            size = 20.dp,
                            tint = if (granted) DialGreen else colors.tertiaryContent,
                        )
                    }
                },
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    DialText(
        "If a toggle is greyed out, use the previous step to allow restricted settings in App info.",
        style = IosTypography.footnote,
        color = colors.tertiaryContent,
    )
    Spacer(Modifier.height(8.dp))
    DialText(
        "Open app settings",
        color = colors.secondaryContent,
        modifier = Modifier.fillMaxWidth().clickable(onClick = { openAppDetailsSettings(context) }).padding(vertical = 10.dp),
        textAlign = TextAlign.Center,
        style = IosTypography.body,
    )
}
