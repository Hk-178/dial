package com.hk.dial

import android.app.role.RoleManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hk.dial.permissions.SetupScreen
import com.hk.dial.permissions.SetupStore
import com.hk.dial.permissions.isDialAccessibilityEnabled
import com.hk.dial.telecom.CallNotifications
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
            var setupDone by remember { mutableStateOf(SetupStore.isCompleted(context) || hasRequiredSetup(context)) }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                if (!setupDone && hasRequiredSetup(context)) {
                    SetupStore.markCompleted(context)
                    setupDone = true
                }
            }
            if (setupDone) {
                RootShell(openRecentsRequest, keypadNumberRequest)
            } else {
                GlasmioBackdropHost(
                    sampledColor = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                    overlayContent = { SetupScreen(onFinished = { setupDone = true }) },
                )
            }
        }
    }
}

private fun hasRequiredSetup(context: Context): Boolean {
    val rm = context.getSystemService(RoleManager::class.java)
    val defaultDialer = runCatching { rm?.isRoleHeld(RoleManager.ROLE_DIALER) == true }.getOrDefault(false)
    val runtime = com.hk.dial.permissions.DialPermissions.all {
        context.checkSelfPermission(it.permission) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val overlay = Settings.canDrawOverlays(context)
    val fullScreen = CallNotifications.canUseFullScreenIntent(context)
    return defaultDialer && runtime && overlay && fullScreen
}
