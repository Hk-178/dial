package com.hk.dial.data.contacts

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.hk.dial.util.normalizePhoneNumber

/** Writes user edits back to the contacts provider (name, numbers, per-contact ringtone). */
class ContactWriter(private val context: Context) {
    private val resolver get() = context.contentResolver

    fun readRingtone(contactId: Long): String? = runCatching {
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CUSTOM_RINGTONE),
            "${RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            var found: String? = null
            while (cursor.moveToNext()) {
                val value = if (cursor.isNull(0)) null else cursor.getString(0)
                if (!value.isNullOrBlank()) {
                    found = value
                    break
                }
            }
            found
        }
    }.getOrNull()

    fun photoUri(contactId: Long): String? = runCatching {
        resolver.query(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            arrayOf(ContactsContract.Contacts.PHOTO_URI),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    /** Stars or unstars every raw contact of the aggregate contact. */
    fun setStarred(contactId: Long, starred: Boolean): Boolean = runCatching {
        val values = ContentValues().apply { put(RawContacts.STARRED, if (starred) 1 else 0) }
        val updated = resolver.update(
            RawContacts.CONTENT_URI,
            values,
            "${RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
        )
        resolver.update(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            ContentValues(),
            null,
            null,
        )
        updated > 0
    }.getOrDefault(false)

    fun save(
        contactId: Long,
        name: String,
        numbers: List<String>,
        ringtone: String?,
        photo: ByteArray? = null,
        removePhoto: Boolean = false,
    ): Boolean = runCatching {
        val rawIds = mutableListOf<Long>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID),
            "${RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor -> while (cursor.moveToNext()) rawIds += cursor.getLong(0) }
        val primaryRaw = rawIds.firstOrNull() ?: return@runCatching false

        writeName(primaryRaw, name)
        writeNumbers(contactId, primaryRaw, numbers)
        writeRingtone(rawIds, ringtone)
        if (photo != null || removePhoto) writePhoto(rawIds, primaryRaw, photo)

        // Nudge the aggregate row so observers refresh immediately.
        resolver.update(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            ContentValues(),
            null,
            null,
        )
        true
    }.getOrDefault(false)

    private fun writeName(rawId: Long, name: String) {
        val values = ContentValues().apply {
            put(StructuredName.DISPLAY_NAME, name)
            put(StructuredName.GIVEN_NAME, name)
        }
        var dataId: Long? = null
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID),
            "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?",
            arrayOf(rawId.toString(), StructuredName.CONTENT_ITEM_TYPE),
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) dataId = cursor.getLong(0) }
        val id = dataId
        if (id != null) {
            resolver.update(ContentUris.withAppendedId(Data.CONTENT_URI, id), values, null, null)
        } else {
            values.put(Data.RAW_CONTACT_ID, rawId)
            values.put(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
            resolver.insert(Data.CONTENT_URI, values)
        }
    }

    private fun writeNumbers(contactId: Long, rawId: Long, numbers: List<String>) {
        val existing = mutableMapOf<Long, String>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Data._ID, Phone.NUMBER),
            "${Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) existing[cursor.getLong(0)] = cursor.getString(1).orEmpty()
        }

        val remaining = numbers.map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        existing.forEach { (dataId, oldNumber) ->
            val index = remaining.indexOfFirst { normalizePhoneNumber(it) == normalizePhoneNumber(oldNumber) }
            if (index >= 0) {
                val updated = remaining.removeAt(index)
                if (updated != oldNumber) {
                    resolver.update(
                        ContentUris.withAppendedId(Data.CONTENT_URI, dataId),
                        ContentValues().apply { put(Phone.NUMBER, updated) },
                        null,
                        null,
                    )
                }
            } else {
                resolver.delete(ContentUris.withAppendedId(Data.CONTENT_URI, dataId), null, null)
            }
        }
        remaining.forEach { number ->
            resolver.insert(
                Data.CONTENT_URI,
                ContentValues().apply {
                    put(Data.RAW_CONTACT_ID, rawId)
                    put(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                    put(Phone.NUMBER, number)
                    put(Phone.TYPE, Phone.TYPE_MOBILE)
                },
            )
        }
    }

    private fun writeRingtone(rawIds: List<Long>, ringtone: String?) {
        val values = ContentValues().apply { put(RawContacts.CUSTOM_RINGTONE, ringtone) }
        rawIds.forEach { rawId ->
            resolver.update(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), values, null, null)
        }
    }

    private fun writePhoto(rawIds: List<Long>, rawId: Long, photo: ByteArray?) {
        val idList = rawIds.joinToString(",")
        resolver.delete(
            Data.CONTENT_URI,
            "${Data.RAW_CONTACT_ID} IN ($idList) AND ${Data.MIMETYPE} = ?",
            arrayOf(Photo.CONTENT_ITEM_TYPE),
        )
        if (photo == null) return
        resolver.insert(
            Data.CONTENT_URI,
            ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, Photo.CONTENT_ITEM_TYPE)
                put(Photo.PHOTO, photo)
            },
        )
    }
}
