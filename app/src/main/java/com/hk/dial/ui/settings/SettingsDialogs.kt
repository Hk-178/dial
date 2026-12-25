package com.hk.dial.ui.settings

import android.content.Context
import androidx.compose.runtime.Composable
import com.hk.dial.data.contacts.ContactAccount
import com.hk.dial.data.update.UpdateInfo
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonRole
import io.github.neoruaa.glasmio.ui.GlasmioAlertButtonSpec
import io.github.neoruaa.glasmio.ui.GlasmioAlertDialog
import java.io.File

@Composable
internal fun SettingsDialogs(
    context: Context,
    showUpdateSheet: Boolean,
    updateState: UpdateState,
    downloading: Boolean,
    downloadProgress: Float,
    downloadedApk: File?,
    showMoveConfirm: Boolean,
    localContactCount: Int,
    defaultAccount: ContactAccount,
    showRemoveDefaultWallpaper: Boolean,
    updateAlert: String?,
    onDismissUpdateSheet: () -> Unit,
    onDownload: (UpdateInfo) -> Unit,
    onInstall: (File) -> Unit,
    onDismissMoveConfirm: () -> Unit,
    onConfirmMove: () -> Unit,
    onDismissRemoveDefaultWallpaper: () -> Unit,
    onConfirmRemoveDefaultWallpaper: () -> Unit,
    onDismissUpdateAlert: () -> Unit,
) {

    if (showUpdateSheet) {
        UpdateSheet(
            state = updateState,
            downloading = downloading,
            downloadProgress = downloadProgress,
            downloadedApk = downloadedApk,
            onDismiss = onDismissUpdateSheet,
            onDownload = onDownload,
            onInstall = onInstall,
        )
    }

    GlasmioAlertDialog(
        visible = showMoveConfirm,
        title = "Move local contacts?",
        message = "$localContactCount contact${if (localContactCount == 1) "" else "s"} stored only on this phone will be moved to ${defaultAccount.label}. Contacts already in that account with the same number are skipped.",
        onDismissRequest = onDismissMoveConfirm,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                onClick = onDismissMoveConfirm,
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = "Move",
                onClick = onConfirmMove,
                role = GlasmioAlertButtonRole.Default,
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = showRemoveDefaultWallpaper,
        title = "Remove default wallpaper?",
        message = "This will remove the default call wallpaper. Contacts with custom wallpapers will keep them.",
        onDismissRequest = onDismissRemoveDefaultWallpaper,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "Cancel",
                onClick = onDismissRemoveDefaultWallpaper,
                role = GlasmioAlertButtonRole.Cancel,
            ),
            GlasmioAlertButtonSpec(
                label = "Remove",
                onClick = onConfirmRemoveDefaultWallpaper,
                role = GlasmioAlertButtonRole.Destructive,
            ),
        ),
    )

    GlasmioAlertDialog(
        visible = updateAlert != null,
        title = "Updates",
        message = updateAlert,
        onDismissRequest = onDismissUpdateAlert,
        buttons = listOf(
            GlasmioAlertButtonSpec(
                label = "OK",
                onClick = onDismissUpdateAlert,
                role = GlasmioAlertButtonRole.Cancel,
            )
        ),
    )
}
