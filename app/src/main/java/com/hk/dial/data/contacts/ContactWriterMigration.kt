package com.hk.dial.data.contacts

import android.content.ContentUris
import android.content.ContentValues
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.RawContacts
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.phoneMatchKey

/** Account migration and custom-ringtone maintenance for contacts. */
internal const val LEGACY_LOCAL_ACCOUNT = "com.android.contacts"

    /** Number of aggregated contacts stored only on this phone. */
    internal fun ContactWriter.migrateLocalContactCount(): Int = runCatching {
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
    internal fun ContactWriter.migrateMoveLocalContacts(accountName: String, accountType: String): Pair<Int, Int> = runCatching {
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
    internal fun ContactWriter.migrateMoveContact(contactId: Long, accountName: String, accountType: String): Boolean = runCatching {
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

    internal fun ContactWriter.migrateListCustomRingtones(): List<Pair<Long, String>> {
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

    internal fun ContactWriter.migrateClearCustomRingtone(contactId: Long): Boolean = runCatching {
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
