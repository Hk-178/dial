package com.hk.dial.data.contacts

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Im
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts

data class ContactNameParts(
    val first: String = "",
    val middle: String = "",
    val last: String = "",
) {
    val displayName: String
        get() = listOf(first, middle, last).filter { it.isNotBlank() }.joinToString(" ")
}

data class EditableNumber(
    val number: String,
    val type: Int = Phone.TYPE_MOBILE,
)

data class ContactEditData(
    val nameParts: ContactNameParts = ContactNameParts(),
    val numbers: List<EditableNumber> = emptyList(),
    val emails: List<String> = emptyList(),
    val ringtone: String? = null,
    val notes: String = "",
    val source: String? = null,
    val whatsApp: String? = null,
)

/** Reads and writes contact rows in the contacts provider. */
class ContactWriter(internal val context: Context) {
    internal val resolver get() = context.contentResolver

    private companion object {
        /** Account type older devices use for contacts stored only on the phone. */
    }

    fun readEditData(contactId: Long): ContactEditData? = runCatching {
        val rawIds = rawIds(contactId)
        val primaryRaw = rawIds.firstOrNull() ?: return@runCatching null
        ContactEditData(
            nameParts = readNameParts(primaryRaw),
            numbers = readNumbers(contactId),
            emails = readEmails(contactId),
            ringtone = readRingtone(contactId),
            notes = readNotes(contactId),
            source = readSource(rawIds),
            whatsApp = readWhatsApp(contactId),
        )
    }.getOrNull()

    fun readNotes(contactId: Long): String = runCatching {
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Note.NOTE),
            "${Data.CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?",
            arrayOf(contactId.toString(), Note.CONTENT_ITEM_TYPE),
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else "" }
    }.getOrNull().orEmpty()

    fun readWhatsApp(contactId: Long): String? = runCatching {
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data.MIMETYPE, Im.PROTOCOL, Im.CUSTOM_PROTOCOL, Im.DATA),
            "${Data.CONTACT_ID} = ? AND (${Data.MIMETYPE} = ? OR ${Data.MIMETYPE} LIKE ?)",
            arrayOf(contactId.toString(), Im.CONTENT_ITEM_TYPE, "%whatsapp%"),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val mime = cursor.getString(0).orEmpty()
                val custom = cursor.getString(2)
                val data = cursor.getString(3)
                val isWhatsApp = mime.contains("whatsapp", ignoreCase = true) ||
                    custom?.contains("whatsapp", ignoreCase = true) == true
                if (isWhatsApp && !data.isNullOrBlank()) return@use data
            }
            null
        }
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
        touchAggregate(contactId)
        updated > 0
    }.getOrDefault(false)

    fun deleteContact(contactId: Long): Boolean = runCatching {
        val rawIds = rawIds(contactId)
        var deleted = 0
        rawIds.forEach { rawId ->
            deleted += resolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null)
        }
        deleted > 0
    }.getOrDefault(false)

    fun photoUri(contactId: Long): String? = runCatching {
        resolver.query(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            arrayOf(ContactsContract.Contacts.PHOTO_URI),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    fun save(
        contactId: Long,
        nameParts: ContactNameParts,
        numbers: List<EditableNumber>,
        emails: List<String>,
        ringtone: String?,
        notes: String,
        photo: ByteArray? = null,
        removePhoto: Boolean = false,
    ): Boolean = runCatching {
        val rawIds = rawIds(contactId)
        val primaryRaw = rawIds.firstOrNull() ?: return@runCatching false

        writeName(primaryRaw, nameParts)
        writeNumbers(contactId, primaryRaw, numbers)
        writeEmails(contactId, primaryRaw, emails)
        writeNotes(contactId, primaryRaw, notes)
        writeRingtone(rawIds, ringtone)
        if (photo != null || removePhoto) writePhoto(rawIds, primaryRaw, photo)

        touchAggregate(contactId)
        true
    }.onFailure {
        android.util.Log.e("ContactWriter", "save failed", it)
    }.getOrDefault(false)

    fun create(
        nameParts: ContactNameParts,
        numbers: List<EditableNumber>,
        emails: List<String>,
        ringtone: String?,
        notes: String,
        photo: ByteArray? = null,
        accountName: String? = null,
        accountType: String? = null,
    ): Long? = runCatching {
        val accountValues = ContentValues().apply {
            if (!accountType.isNullOrBlank()) {
                put(RawContacts.ACCOUNT_NAME, accountName)
                put(RawContacts.ACCOUNT_TYPE, accountType)
            }
        }
        val rawUri = resolver.insert(RawContacts.CONTENT_URI, accountValues) ?: return@runCatching null
        val rawId = ContentUris.parseId(rawUri)
        if (rawId <= 0) return@runCatching null

        val displayName = nameParts.displayName
        if (displayName.isNotBlank() || nameParts.first.isNotBlank() || nameParts.last.isNotBlank()) {
            resolver.insert(Data.CONTENT_URI, ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
                put(StructuredName.GIVEN_NAME, nameParts.first)
                put(StructuredName.MIDDLE_NAME, nameParts.middle)
                put(StructuredName.FAMILY_NAME, nameParts.last)
                put(StructuredName.DISPLAY_NAME, displayName)
            })
        }
        numbers.filter { it.number.isNotBlank() }.forEach { number ->
            resolver.insert(Data.CONTENT_URI, ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, Phone.CONTENT_ITEM_TYPE)
                put(Phone.NUMBER, number.number)
                put(Phone.TYPE, number.type)
            })
        }
        emails.filter { it.isNotBlank() }.forEach { email ->
            resolver.insert(Data.CONTENT_URI, ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, Email.CONTENT_ITEM_TYPE)
                put(Email.ADDRESS, email)
                put(Email.TYPE, Email.TYPE_MOBILE)
            })
        }
        if (notes.isNotBlank()) {
            resolver.insert(Data.CONTENT_URI, ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, Note.CONTENT_ITEM_TYPE)
                put(Note.NOTE, notes)
            })
        }
        if (photo != null) {
            resolver.insert(Data.CONTENT_URI, ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, Photo.CONTENT_ITEM_TYPE)
                put(Photo.PHOTO, photo)
                put(Photo.IS_SUPER_PRIMARY, 1)
            })
        }
        if (ringtone != null) {
            resolver.update(
                ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId),
                ContentValues().apply { put(RawContacts.CUSTOM_RINGTONE, ringtone) },
                null,
                null,
            )
        }

        // resolve aggregate contact id
        val contactId = resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID),
            "${RawContacts._ID} = ?",
            arrayOf(rawId.toString()),
            null,
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else null } ?: rawId
        touchAggregate(contactId)
        contactId
    }.onFailure {
        android.util.Log.e("ContactWriter", "create failed", it)
    }.getOrNull()

    internal fun rawIds(contactId: Long): List<Long> {
        val ids = mutableListOf<Long>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID),
            "${RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor -> while (cursor.moveToNext()) ids += cursor.getLong(0) }
        return ids
    }




    fun localContactCount(): Int = migrateLocalContactCount()

    fun moveLocalContacts(accountName: String, accountType: String): Pair<Int, Int> =
        migrateMoveLocalContacts(accountName, accountType)

    fun moveContact(contactId: Long, accountName: String, accountType: String): Boolean =
        migrateMoveContact(contactId, accountName, accountType)

    fun listCustomRingtones(): List<Pair<Long, String>> = migrateListCustomRingtones()

    fun clearCustomRingtone(contactId: Long): Boolean = migrateClearCustomRingtone(contactId)

    /** Updates only the contact's photo, leaving all other contact data untouched. */
    fun setPhoto(contactId: Long, photo: ByteArray?): Boolean = runCatching {
        val rawIds = rawIds(contactId)
        val primaryRaw = rawIds.firstOrNull() ?: return@runCatching false
        writePhoto(rawIds, primaryRaw, photo)
        touchAggregate(contactId)
        true
    }.getOrDefault(false)


}
