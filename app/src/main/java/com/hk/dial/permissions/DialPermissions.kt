package com.hk.dial.permissions

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.content.ComponentName
import android.text.TextUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

data class DialPermission(
    val permission: String,
    val title: String,
    val why: String,
    val symbol: String,
)

val DialPermissions = listOf(
    DialPermission(
        Manifest.permission.READ_CONTACTS,
        "Contacts",
        "Read your contacts to show names and photos.",
        "person.crop.circle",
    ),
    DialPermission(
        Manifest.permission.WRITE_CONTACTS,
        "Edit contacts",
        "Add, star and edit contacts.",
        "person.crop.circle.badge.plus",
    ),
    DialPermission(
        Manifest.permission.READ_CALL_LOG,
        "Call history",
        "Show your recent calls.",
        "clock.arrow.circlepath",
    ),
    DialPermission(
        Manifest.permission.WRITE_CALL_LOG,
        "Manage calls",
        "Delete entries from your call history.",
        "trash",
    ),
    DialPermission(
        Manifest.permission.CALL_PHONE,
        "Phone",
        "Place calls directly from the dialer.",
        "phone",
    ),
    DialPermission(
        Manifest.permission.READ_PHONE_STATE,
        "Phone state",
        "Know the SIM state while calling.",
        "simcard",
    ),
    DialPermission(
        Manifest.permission.POST_NOTIFICATIONS,
        "Call alerts",
        "Show incoming calls over other apps.",
        "bell.badge",
    ),
    DialPermission(
        Manifest.permission.RECORD_AUDIO,
        "Microphone",
        "Record calls when you tap Record.",
        "mic",
    ),
    DialPermission(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        },
        "Storage",
        "Save and play your call recordings.",
        "folder",
    ),
)

@Stable
class DialPermissionsState(
    val granted: Map<String, Boolean>,
    val request: () -> Unit,
    val requestPermission: (String) -> Unit,
    val openSettings: () -> Unit,
) {
    val allGranted: Boolean get() = granted.values.all { it }
    val grantedCount: Int get() = granted.values.count { it }
}

@Composable
fun rememberDialPermissions(): DialPermissionsState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var granted by remember { mutableStateOf(readGrantedPermissions(context)) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted = readGrantedPermissions(context) }

    // Both the permission dialog and the system settings page pause this activity.
    // Re-read on every return so rows, the counter and the root switch stay in sync.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START || event == Lifecycle.Event.ON_RESUME) {
                granted = readGrantedPermissions(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    return DialPermissionsState(
        granted = granted,
        request = {
            val missing = DialPermissions.map { it.permission }.filter { granted[it] != true }
            if (missing.isNotEmpty()) launcher.launch(missing.toTypedArray())
        },
        requestPermission = { permission -> launcher.launch(arrayOf(permission)) },
        openSettings = {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
}

private fun readGrantedPermissions(context: Context): Map<String, Boolean> =
    DialPermissions.associate {
        it.permission to (context.checkSelfPermission(it.permission) == PackageManager.PERMISSION_GRANTED)
    }

fun isDialAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, "com.hk.dial.telecom.CallRecordingAccessibilityService")
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) {
        val component = ComponentName.unflattenFromString(splitter.next()) ?: continue
        if (component == expected) return true
    }
    return enabled.contains(context.packageName + "/.telecom.CallRecordingAccessibilityService")
}

fun openAppDetailsSettings(context: Context) {
    try {
        context.startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: Throwable) {
    }
}

/**
 * Opens Dial's accessibility service settings, trying to highlight the service first.
 * Falls back to the main Accessibility settings page. Shows a short hint before leaving.
 */
fun openAccessibilityServiceSettings(context: Context) {
    val component = ComponentName(context, "com.hk.dial.telecom.CallRecordingAccessibilityService")
    android.widget.Toast.makeText(context, "Downloaded apps → Dial", android.widget.Toast.LENGTH_SHORT).show()
    val detail = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").apply {
            putExtra(Intent.EXTRA_COMPONENT_NAME, component.flattenToString())
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else null
    val opened = detail != null && runCatching { context.startActivity(detail) }.isSuccess
    if (!opened) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Throwable) {
        }
    }
}
