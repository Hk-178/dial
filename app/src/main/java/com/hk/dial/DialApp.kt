package com.hk.dial

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.hk.dial.permissions.PermissionsScreen
import com.hk.dial.permissions.rememberDialPermissions
import com.hk.dial.theme.DialTheme
import com.hk.dial.ui.RootShell
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost

@Composable
fun DialApp() {
    DialTheme {
        val permissions = rememberDialPermissions()
        if (permissions.allGranted) {
            RootShell()
        } else {
            GlasmioBackdropHost(
                sampledColor = Color.Black,
                modifier = Modifier.fillMaxSize(),
                overlayContent = { PermissionsScreen(permissions) },
            )
        }
    }
}
