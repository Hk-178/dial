package com.hk.dial

import androidx.compose.runtime.Composable
import com.hk.dial.permissions.PermissionsScreen
import com.hk.dial.permissions.rememberDialPermissions
import com.hk.dial.theme.DialTheme
import com.hk.dial.ui.RootShell

@Composable
fun DialApp() {
    DialTheme {
        val permissions = rememberDialPermissions()
        if (permissions.allGranted) {
            RootShell()
        } else {
            PermissionsScreen(permissions)
        }
    }
}
