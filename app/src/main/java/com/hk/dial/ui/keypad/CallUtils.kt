package com.hk.dial.ui.keypad

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager

fun placeCall(context: Context, number: String, account: PhoneAccountHandle? = null) {
    val clean = number.trim()
    if (clean.isBlank()) return
    com.hk.dial.ui.calls.LastDialed.number = clean
    com.hk.dial.ui.call.CallSession.begin(clean)
    val uri = Uri.parse("tel:${Uri.encode(clean)}")
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    val placed = runCatching {
        if (telecom != null) {
            val extras = android.os.Bundle().apply {
                if (account != null) putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
            }
            telecom.placeCall(uri, extras)
            true
        } else false
    }.getOrDefault(false)
    if (!placed) {
        val intent = Intent(Intent.ACTION_CALL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply {
            if (account != null) putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, account)
        }
        val started = runCatching { context.startActivity(intent) }.isSuccess
        if (!started) {
            runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

fun availableCallAccounts(context: Context): List<PhoneAccountHandle> {
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return emptyList()
    return runCatching { telecom.callCapablePhoneAccounts ?: emptyList() }.getOrDefault(emptyList())
}

fun wifiCallingAvailable(context: Context): Boolean = runCatching {
    Settings.Global.getInt(context.contentResolver, "wfc_ims_enabled", 0) == 1
}.getOrDefault(false)
