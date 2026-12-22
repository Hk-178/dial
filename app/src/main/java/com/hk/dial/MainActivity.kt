package com.hk.dial

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.hk.dial.telecom.CallNotifications

class MainActivity : ComponentActivity() {
    /** Set when a notification asks for the Recents tab; consumed by RootShell. */
    private val openRecentsRequest = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        com.hk.dial.data.logs.CrashLogStore.install(this)
        super.onCreate(savedInstanceState)
        openRecentsRequest.value =
            intent?.getBooleanExtra(CallNotifications.EXTRA_OPEN_RECENTS, false) == true
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { DialApp(openRecentsRequest) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(CallNotifications.EXTRA_OPEN_RECENTS, false)) {
            openRecentsRequest.value = true
        }
    }

    override fun onResume() {
        super.onResume()
        AppVisibility.resumed = true
    }

    override fun onPause() {
        AppVisibility.resumed = false
        super.onPause()
    }
}
