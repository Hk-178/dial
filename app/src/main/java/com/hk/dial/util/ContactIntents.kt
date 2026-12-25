package com.hk.dial.util

import android.content.Context
import android.content.Intent
import android.provider.ContactsContract

/** Opens the system contact editor with [number] prefilled. */
fun openAddContact(context: Context, number: String) {
    if (number.isBlank()) return
    val intent = Intent(ContactsContract.Intents.Insert.ACTION)
        .setType(ContactsContract.RawContacts.CONTENT_TYPE)
        .putExtra(ContactsContract.Intents.Insert.PHONE, number)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}
