package com.hk.dial.data.contacts

import android.content.ContentUris
import android.content.ContentValues
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.Photo
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.sameNumber

/** Field-level reads and writes for contact rows in the contacts provider. */
    internal fun ContactWriter.readNameParts(rawId: Long): ContactNameParts {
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

    internal fun ContactWriter.readNumbers(contactId: Long): List<EditableNumber> {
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

    internal fun ContactWriter.readEmails(contactId: Long): List<String> {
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

    internal fun ContactWriter.readRingtone(contactId: Long): String? {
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

    internal fun ContactWriter.readSource(rawIds: List<Long>): String? {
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

    internal fun ContactWriter.writeName(rawId: Long, parts: ContactNameParts) {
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

    internal fun ContactWriter.writeNumbers(contactId: Long, rawId: Long, numbers: List<EditableNumber>) {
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

    internal fun ContactWriter.writeEmails(contactId: Long, rawId: Long, emails: List<String>) {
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

    internal fun ContactWriter.writeNotes(contactId: Long, rawId: Long, notes: String) {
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

    internal fun ContactWriter.writeRingtone(rawIds: List<Long>, ringtone: String?) {
        val values = ContentValues().apply { put(RawContacts.CUSTOM_RINGTONE, ringtone) }
        rawIds.forEach { rawId ->
            resolver.update(ContentUris.withAppendedId(RawContacts.CONTENT_URI, rawId), values, null, null)
        }
    }

    internal fun ContactWriter.writePhoto(rawIds: List<Long>, rawId: Long, photo: ByteArray?) {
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

    internal fun ContactWriter.firstDataId(rawId: Long, mimeType: String): Long? {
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

    internal fun ContactWriter.touchAggregate(contactId: Long) {
        resolver.update(
            ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId),
            ContentValues(),
            null,
            null,
        )
    }
