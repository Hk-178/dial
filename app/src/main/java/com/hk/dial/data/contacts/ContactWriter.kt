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
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.phoneMatchKey
import com.hk.dial.util.sameNumber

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
class ContactWriter(private val context: Context) {
    private val resolver get() = context.contentResolver

    private companion object {
        /** Account type older devices use for contacts stored only on the phone. */
        const val LEGACY_LOCAL_ACCOUNT = "com.android.contacts"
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

    private fun rawIds(contactId: Long): List<Long> {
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

    private fun readNameParts(rawId: Long): ContactNameParts {
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(StructuredName.DISPLAY_NAME, StructuredName.GIVEN_NAME, StructuredName.MIDDLE_NAME, StructuredName.FAMILY_NAME),
            "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?",
            arrayOf(rawId.toString(), StructuredName.CONTENT_ITEM_TYPE),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val display = cursor.getString(0).orEmpty()
                val first = cursor.getString(1).orEmpty()
                val middle = cursor.getString(2).orEmpty()
                val last = cursor.getString(3).orEmpty()
                val parts = ContactNameParts(first = first, middle = middle, last = last)
                if (parts.displayName.isNotBlank()) return parts
                if (display.isNotBlank()) return ContactNameParts(first = display)
            }
        }
        return ContactNameParts()
    }

    private fun readNumbers(contactId: Long): List<EditableNumber> {
        val out = mutableListOf<EditableNumber>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER, Phone.TYPE),
            "${Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val number = cursor.getString(0).orEmpty()
                if (number.isNotBlank()) out += EditableNumber(number, cursor.getInt(1))
            }
        }
        return out
    }

    private fun readEmails(contactId: Long): List<String> {
        val out = mutableListOf<String>()
        resolver.query(
            Email.CONTENT_URI,
            arrayOf(Email.ADDRESS),
            "${Email.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val address = cursor.getString(0).orEmpty()
                if (address.isNotBlank()) out += address
            }
        }
        return out
    }

    private fun readRingtone(contactId: Long): String? {
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CUSTOM_RINGTONE),
            "${RawContacts.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val value = if (cursor.isNull(0)) null else cursor.getString(0)
                if (!value.isNullOrBlank()) return value
            }
        }
        return null
    }

    private fun readSource(rawIds: List<Long>): String? {
        val sources = mutableSetOf<String>()
        val selection = "${RawContacts._ID} IN (${rawIds.joinToString(",")})"
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.ACCOUNT_TYPE, RawContacts.ACCOUNT_NAME),
            selection,
            null,
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val type = cursor.getString(0)
                val account = cursor.getString(1)
                sources += when {
                    type == null -> "Device"
                    type.contains("google", ignoreCase = true) -> "Google"
                    type.contains("whatsapp", ignoreCase = true) -> "WhatsApp"
                    type.contains("sim", ignoreCase = true) -> "SIM"
                    type.contains("com.android.contacts", ignoreCase = true) -> "Device"
                    else -> account?.substringBefore('@')?.takeIf { it.isNotBlank() } ?: type
                }
            }
        }
        return sources.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    private fun writeName(rawId: Long, parts: ContactNameParts) {
        val values = ContentValues().apply {
            put(StructuredName.DISPLAY_NAME, parts.displayName)
            put(StructuredName.GIVEN_NAME, parts.first)
            put(StructuredName.MIDDLE_NAME, parts.middle)
            put(StructuredName.FAMILY_NAME, parts.last)
        }
        val dataId = firstDataId(rawId, StructuredName.CONTENT_ITEM_TYPE)
        if (dataId != null) {
            resolver.update(ContentUris.withAppendedId(Data.CONTENT_URI, dataId), values, null, null)
        } else {
            values.put(Data.RAW_CONTACT_ID, rawId)
            values.put(Data.MIMETYPE, StructuredName.CONTENT_ITEM_TYPE)
            resolver.insert(Data.CONTENT_URI, values)
        }
    }

    private fun writeNumbers(contactId: Long, rawId: Long, numbers: List<EditableNumber>) {
        val existing = mutableMapOf<Long, Pair<String, Int>>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Data._ID, Phone.NUMBER, Phone.TYPE),
            "${Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) existing[cursor.getLong(0)] = cursor.getString(1).orEmpty() to cursor.getInt(2)
        }

        val remaining = numbers
            .filter { it.number.isNotBlank() }
            .map { it.copy(number = it.number.trim()) }
            .toMutableList()
        val country = phoneCountryIso(context)
        existing.forEach { (dataId, old) ->
            val index = remaining.indexOfFirst { sameNumber(it.number, old.first, country) }
            if (index >= 0) {
                val updated = remaining.removeAt(index)
                if (updated.number != old.first || updated.type != old.second) {
                    resolver.update(
                        ContentUris.withAppendedId(Data.CONTENT_URI, dataId),
                        ContentValues().apply {
                            put(Phone.NUMBER, updated.number)
                            put(Phone.TYPE, updated.type)
                        },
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
                    put(Phone.NUMBER, number.number)
                    put(Phone.TYPE, number.type)
                },
            )
        }
    }

    private fun writeEmails(contactId: Long, rawId: Long, emails: List<String>) {
        val existing = mutableMapOf<Long, String>()
        resolver.query(
            Email.CONTENT_URI,
            arrayOf(Data._ID, Email.ADDRESS),
            "${Email.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor -> while (cursor.moveToNext()) existing[cursor.getLong(0)] = cursor.getString(1).orEmpty() }

        val remaining = emails.map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        existing.forEach { (dataId, old) ->
            val index = remaining.indexOfFirst { it.equals(old, ignoreCase = true) }
            if (index >= 0) {
                val updated = remaining.removeAt(index)
                if (updated != old) {
                    resolver.update(
                        ContentUris.withAppendedId(Data.CONTENT_URI, dataId),
                        ContentValues().apply { put(Email.ADDRESS, updated) },
                        null,
                        null,
                    )
                }
            } else {
                resolver.delete(ContentUris.withAppendedId(Data.CONTENT_URI, dataId), null, null)
            }
        }
        remaining.forEach { address ->
            resolver.insert(
                Data.CONTENT_URI,
                ContentValues().apply {
                    put(Data.RAW_CONTACT_ID, rawId)
                    put(Data.MIMETYPE, Email.CONTENT_ITEM_TYPE)
                    put(Email.ADDRESS, address)
                    put(Email.TYPE, Email.TYPE_HOME)
                },
            )
        }
    }

    private fun writeNotes(contactId: Long, rawId: Long, notes: String) {
        resolver.delete(
            Data.CONTENT_URI,
            "${Data.CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?",
            arrayOf(contactId.toString(), Note.CONTENT_ITEM_TYPE),
        )
        if (notes.isBlank()) return
        resolver.insert(
            Data.CONTENT_URI,
            ContentValues().apply {
                put(Data.RAW_CONTACT_ID, rawId)
                put(Data.MIMETYPE, Note.CONTENT_ITEM_TYPE)
                put(Note.NOTE, notes)
            },
        )
    }

    private fun writeRingtone(rawIds: List<Long>, ringtone: String?) {
        val values = ContentValues().apply { put(RawContacts.CUSTOM_RINGTONE, ringtone) }
        rawIds.forEach { rawId ->
            resolver.update(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), values, null, null)
        }
    }

    /** Number of aggregated contacts stored only on this phone. */
    fun localContactCount(): Int = runCatching {
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID),
            "(${RawContacts.ACCOUNT_TYPE} IS NULL OR ${RawContacts.ACCOUNT_TYPE} = ?) AND ${RawContacts.DELETED} = 0",
            arrayOf(LEGACY_LOCAL_ACCOUNT),
            null,
        )?.use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getLong(0)) }.size
        } ?: 0
    }.getOrDefault(0)

    /**
     * Copies every local raw contact into [accountName]/[accountType] and
     * deletes the local original. Contacts whose numbers already exist in the
     * target account are skipped, so nothing is duplicated.
     * Returns (moved, skipped).
     */
    fun moveLocalContacts(accountName: String, accountType: String): Pair<Int, Int> = runCatching {
        val country = phoneCountryIso(context)
        val existing = HashSet<String>()
        resolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.NUMBER),
            "${RawContacts.ACCOUNT_TYPE} = ? AND ${RawContacts.ACCOUNT_NAME} = ?",
            arrayOf(accountType, accountName),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                cursor.getString(0)?.let { existing += phoneMatchKey(it, country) }
            }
        }

        val localRawIds = mutableListOf<Long>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts._ID),
            "(${RawContacts.ACCOUNT_TYPE} IS NULL OR ${RawContacts.ACCOUNT_TYPE} = ?) AND ${RawContacts.DELETED} = 0",
            arrayOf(LEGACY_LOCAL_ACCOUNT),
            null,
        )?.use { cursor -> while (cursor.moveToNext()) localRawIds += cursor.getLong(0) }

        var moved = 0
        var skipped = 0
        localRawIds.forEach { rawId ->
            val rows = ContactDataCodec.readRows(resolver, rawId)
            val numbers = rows.filter { it.mimeType == Phone.CONTENT_ITEM_TYPE }
                .mapNotNull { (it.columns[Phone.NUMBER] as? SavedValue.Text)?.value }
                .map { phoneMatchKey(it, country) }
                .filter { it.isNotEmpty() }
            if (numbers.any { it in existing }) {
                skipped++
                return@forEach
            }
            val newUri = resolver.insert(
                RawContacts.CONTENT_URI,
                ContentValues().apply {
                    put(RawContacts.ACCOUNT_NAME, accountName)
                    put(RawContacts.ACCOUNT_TYPE, accountType)
                },
            ) ?: return@forEach
            val newRawId = ContentUris.parseId(newUri)
            ContactDataCodec.writeRows(resolver, newRawId, rows)
            resolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null)
            numbers.forEach { existing += it }
            moved++
        }
        moved to skipped
    }.getOrDefault(0 to 0)

    /**
     * Moves the contact's primary raw contact into [accountName]/[accountType],
     * keeping every data row, favourite flag and ringtone. Aggregation merges it
     * with an existing contact in that account instead of duplicating it.
     */
    fun moveContact(contactId: Long, accountName: String, accountType: String): Boolean = runCatching {
        val rawId = rawIds(contactId).firstOrNull() ?: return@runCatching false
        val raw = resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.ACCOUNT_TYPE, RawContacts.STARRED, RawContacts.CUSTOM_RINGTONE),
            "${RawContacts._ID} = ?",
            arrayOf(rawId.toString()),
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) Triple(cursor.getString(0), cursor.getInt(1), cursor.getString(2)) else null
        } ?: return@runCatching false
        if (raw.first == accountType) return@runCatching true
        val rows = ContactDataCodec.readRows(resolver, rawId)
        val newUri = resolver.insert(
            RawContacts.CONTENT_URI,
            ContentValues().apply {
                put(RawContacts.ACCOUNT_NAME, accountName)
                put(RawContacts.ACCOUNT_TYPE, accountType)
                put(RawContacts.STARRED, raw.second)
                put(RawContacts.CUSTOM_RINGTONE, raw.third)
            },
        ) ?: return@runCatching false
        val newRawId = ContentUris.parseId(newUri)
        ContactDataCodec.writeRows(resolver, newRawId, rows)
        resolver.delete(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), null, null)
        true
    }.getOrDefault(false)

    /** Updates only the contact's photo, leaving all other contact data untouched. */
    fun setPhoto(contactId: Long, photo: ByteArray?): Boolean = runCatching {
        val rawIds = rawIds(contactId)
        val primaryRaw = rawIds.firstOrNull() ?: return@runCatching false
        writePhoto(rawIds, primaryRaw, photo)
        touchAggregate(contactId)
        true
    }.getOrDefault(false)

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

    private fun firstDataId(rawId: Long, mimeType: String): Long? {
        var id: Long? = null
        resolver.query(
            Data.CONTENT_URI,
            arrayOf(Data._ID),
            "${Data.RAW_CONTACT_ID} = ? AND ${Data.MIMETYPE} = ?",
            arrayOf(rawId.toString(), mimeType),
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) id = cursor.getLong(0) }
        return id
    }

    private fun touchAggregate(contactId: Long) {
        resolver.update(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            ContentValues(),
            null,
            null,
        )
    }

    fun listCustomRingtones(): List<Pair<Long, String>> {
        val out = linkedMapOf<Long, String>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID, RawContacts.CUSTOM_RINGTONE),
            "${RawContacts.CUSTOM_RINGTONE} IS NOT NULL AND ${RawContacts.CUSTOM_RINGTONE} != ''",
            null,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(RawContacts.CONTACT_ID)
            val ringCol = cursor.getColumnIndex(RawContacts.CUSTOM_RINGTONE)
            while (cursor.moveToNext()) {
                val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                val ring = if (ringCol >= 0) cursor.getString(ringCol).orEmpty() else continue
                if (id > 0 && ring.isNotBlank()) out[id] = ring
            }
        }
        return out.map { it.key to it.value }
    }

    fun clearCustomRingtone(contactId: Long): Boolean = runCatching {
        val rawIds = rawIds(contactId)
        rawIds.forEach { rawId ->
            resolver.update(
                ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId),
                ContentValues().apply { putNull(RawContacts.CUSTOM_RINGTONE) },
                null,
                null,
            )
        }
        touchAggregate(contactId)
        true
    }.getOrDefault(false)
}
