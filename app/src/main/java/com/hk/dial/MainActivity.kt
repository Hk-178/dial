package com.hk.dial

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import com.hk.dial.telecom.CallNotifications
import com.hk.dial.telecom.CallRegistry
import com.hk.dial.ui.keypad.placeCall

class MainActivity : ComponentActivity() {
    /** Set when a notification asks for the Recents tab; consumed by RootShell. */
    private val openRecentsRequest = mutableStateOf(false)

    /** tel: intents fill the keypad without placing a call; consumed by RootShell. */
    private val keypadNumberRequest = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        com.hk.dial.data.logs.CrashLogStore.install(this)
        super.onCreate(savedInstanceState)
        openRecentsRequest.value =
            intent?.getBooleanExtra(CallNotifications.EXTRA_OPEN_RECENTS, false) == true
        handleCallIntent(intent)
        handleTelIntent(intent)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent { DialApp(openRecentsRequest, keypadNumberRequest) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(CallNotifications.EXTRA_OPEN_RECENTS, false)) {
            openRecentsRequest.value = true
        }
        handleCallIntent(intent)
        handleTelIntent(intent)
    }

    /**
     * A tel: link (ACTION_DIAL / ACTION_VIEW) only prefills the keypad - Dial never
     * auto-calls just because an intent carried a number.
     */
    private fun handleTelIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (!"tel".equals(data.scheme, ignoreCase = true)) return
        val number = data.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return
        Log.i(TAG, "Prefilling the keypad from a tel: intent")
        keypadNumberRequest.value = number
        // Consume the data so the same number is not refilled on activity recreation.
        intent.data = null
    }

    /**
     * Performs the call actions delivered as activity intents from notifications:
     * answer the ringing call, or clear the missed entry and open call back / message.
     */
    private fun handleCallIntent(intent: Intent?) {
        intent ?: return
        val action = intent.action ?: return
        if (action != CallNotifications.ACTION_ANSWER &&
            action != CallNotifications.ACTION_CALL_BACK &&
            action != CallNotifications.ACTION_MESSAGE
        ) {
            return
        }
        when (action) {
            CallNotifications.ACTION_ANSWER -> {
                val id = intent.getLongExtra(CallNotifications.EXTRA_CALL_ID, -1L)
                val call = CallRegistry.callById(id)
                if (call != null) {
                    Log.i(TAG, "Answering call $id from notification")
                    CallRegistry.answer(call.call)
                } else {
                    Log.w(TAG, "Answer action for unknown call $id")
                }
            }
            else -> {
                val number = intent.getStringExtra(CallNotifications.EXTRA_NUMBER).orEmpty()
                val callBack = action == CallNotifications.ACTION_CALL_BACK
                Log.i(TAG, "${if (callBack) "Call back" else "Message"} for $number from notification")
                CallNotifications.removeMissed(this, number)
                if (callBack) {
                    placeCall(this, number)
                } else {
                    val target = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        startActivity(target)
                    } catch (t: Throwable) {
                        Log.e(TAG, "Could not launch message for $number", t)
                    }
                }
            }
        }
        // Don't handle the same intent again if the activity is recreated.
        setIntent(Intent(this, MainActivity::class.java))
    }

    override fun onResume() {
        super.onResume()
        AppVisibility.resumed = true
    }

    override fun onPause() {
        AppVisibility.resumed = false
        super.onPause()
    }

    private companion object {
        const val TAG = "DialCalls"
    }
}
