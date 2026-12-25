package com.hk.dial.ui.settings

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.hk.dial.data.update.UpdateChecker
import com.hk.dial.data.update.UpdateCheckResult
import kotlinx.coroutines.launch
import java.io.File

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
