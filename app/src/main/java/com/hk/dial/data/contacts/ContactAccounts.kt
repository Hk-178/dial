package com.hk.dial.data.contacts

import android.accounts.AccountManager
import android.content.Context
import android.provider.ContactsContract.RawContacts

/** An account a contact can be saved to: a Google account or the local Phone account. */
data class ContactAccount(
    val name: String?,
    val type: String?,
    val label: String,
) {
    val isLocal: Boolean get() = type.isNullOrBlank()
    val key: String get() = if (isLocal) LOCAL_KEY else "$type|$name"

    companion object {
        const val LOCAL_KEY = "local"
    }
}

/**
 * Lists the accounts that can hold contacts and remembers which one new
 * contacts are saved to by default.
 */
object ContactAccounts {
    private const val PREFS = "dial_settings"
    private const val KEY_DEFAULT = "default_contact_account"
    private const val GOOGLE = "com.google"

    /**
     * Phone first, then every Google account. Google accounts come from
     * AccountManager when permitted and from raw contacts already on the
     * device otherwise, so the list never depends on GET_ACCOUNTS being granted.
     */
    fun available(context: Context): List<ContactAccount> {
        val google = linkedMapOf<String, ContactAccount>()
        runCatching {
            AccountManager.get(context).getAccountsByType(GOOGLE).forEach { account ->
                val name = account.name ?: return@forEach
                google[name] = ContactAccount(name, account.type, name)
            }
        }
        runCatching {
            context.contentResolver.query(
                RawContacts.CONTENT_URI,
                arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
                "${RawContacts.ACCOUNT_TYPE} = ? AND ${RawContacts.DELETED} = 0",
                arrayOf(GOOGLE),
                null,
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0) ?: continue
                    google.putIfAbsent(name, ContactAccount(name, cursor.getString(1) ?: GOOGLE, name))
                }
            }
        }
        return listOf(ContactAccount(null, null, "Phone")) + google.values
    }

    /** The account an existing contact's primary raw contact lives in. */
    fun accountFor(context: Context, contactId: Long): ContactAccount? = runCatching {
        context.contentResolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.ACCOUNT_NAME, RawContacts.ACCOUNT_TYPE),
            "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            if (!cursor.moveToNext()) return@use null
            val name = cursor.getString(0)
            val type = cursor.getString(1)
            if (type.isNullOrBlank()) ContactAccount(null, null, "Phone")
            else ContactAccount(name, type, name?.takeIf { it.isNotBlank() } ?: type)
        }
    }.getOrNull()

    fun loadDefault(context: Context): ContactAccount? {
        val key = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DEFAULT, null) ?: return null
        return available(context).firstOrNull { it.key == key }
    }

    fun defaultOrFirst(context: Context): ContactAccount =
        loadDefault(context) ?: ContactAccount(null, null, "Phone")

    fun saveDefault(context: Context, account: ContactAccount) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_DEFAULT, account.key).apply()
    }
}
