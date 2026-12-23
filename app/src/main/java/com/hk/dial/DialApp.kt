package com.hk.dial

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.hk.dial.permissions.PermissionsScreen
import com.hk.dial.permissions.rememberDialPermissions
import com.hk.dial.theme.DialTheme
import com.hk.dial.ui.RootShell
import com.hk.dial.ui.scale.LocalUiScale
import com.hk.dial.ui.scale.PerfMode
import com.hk.dial.ui.scale.rememberUiScale
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost

@Composable
fun DialApp(
    openRecentsRequest: MutableState<Boolean>? = null,
    keypadNumberRequest: MutableState<String?>? = null,
) {
    DialTheme {
        val context = LocalContext.current
        LaunchedEffect(Unit) { PerfMode.load(context) }
        CompositionLocalProvider(LocalUiScale provides rememberUiScale()) {
            val permissions = rememberDialPermissions()
            if (permissions.allGranted) {
                RootShell(openRecentsRequest, keypadNumberRequest)
            } else {
                GlasmioBackdropHost(
                    sampledColor = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                    overlayContent = { PermissionsScreen(permissions) },
                )
            }
        }
    }
}
