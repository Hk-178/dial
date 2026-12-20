package com.hk.dial.permissions

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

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
)

@Stable
class DialPermissionsState(
    val granted: Map<String, Boolean>,
    val request: () -> Unit,
    val openSettings: () -> Unit,
) {
    val allGranted: Boolean get() = granted.values.all { it }
    val grantedCount: Int get() = granted.values.count { it }
}

@Composable
fun rememberDialPermissions(): DialPermissionsState {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refresh++ }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    val granted = remember(refresh) {
        DialPermissions.associate {
            it.permission to (context.checkSelfPermission(it.permission) == PackageManager.PERMISSION_GRANTED)
        }
    }
    return remember(granted) {
        DialPermissionsState(
            granted = granted,
            request = { launcher.launch(DialPermissions.map { it.permission }.toTypedArray()) },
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
}
