package com.hk.dial.data.contacts

import android.content.Context
import android.provider.ContactsContract
import com.hk.dial.util.normalizePhoneNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ContactsRepository(private val context: Context) {
    private val resolver get() = context.contentResolver

    suspend fun loadAll(): List<Contact> = withContext(Dispatchers.IO) {
        val numbersByContact = loadPhoneNumbers()
        val contacts = mutableListOf<Contact>()
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            ContactsContract.Contacts.STARRED,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
        )
        runCatching {
            resolver.query(
                ContactsContract.Contacts.CONTENT_URI,
                projection,
                "${ContactsContract.Contacts.HAS_PHONE_NUMBER} > 0",
                null,
                "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.Contacts._ID)
                val lookupCol = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
                val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
                val photoCol = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_THUMBNAIL_URI)
                val starredCol = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val numbers = numbersByContact[id].orEmpty()
                    if (name.isBlank() && numbers.isEmpty()) continue
                    contacts += Contact(
                        id = id,
                        lookupKey = if (lookupCol >= 0) cursor.getString(lookupCol) else null,
                        name = name.ifBlank { numbers.firstOrNull().orEmpty() },
                        numbers = numbers,
                        photoUri = if (photoCol >= 0) cursor.getString(photoCol) else null,
                        starred = starredCol >= 0 && cursor.getInt(starredCol) == 1,
                    )
                }
            }
        }
        contacts
    }

    private fun loadPhoneNumbers(): Map<Long, List<String>> {
        val map = linkedMapOf<Long, MutableList<String>>()
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val number = if (numCol >= 0) cursor.getString(numCol).orEmpty() else continue
                    val clean = number.trim()
                    if (clean.isEmpty()) continue
                    val list = map.getOrPut(id) { mutableListOf() }
                    if (list.none { normalizePhoneNumber(it) == normalizePhoneNumber(clean) }) list += clean
                }
            }
        }
        return map
    }
}
