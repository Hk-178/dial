package com.hk.dial.data.contacts

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.RawContacts
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/** A deleted contact kept in app storage until it is restored or purged. */
data class TrashEntry(
    val id: String,
    val contactId: Long,
    val name: String,
    val number: String,
    val deletedAt: Long,
    val photoFile: File?,
)

/**
 * Backs up a whole contact (every raw contact and data row, account, photo,
 * favourite, ringtone, wallpaper and sync flag) before it is deleted, and can
 * restore it as a new contact. Entries older than 30 days are purged.
 */
object ContactTrashStore {
    private const val TAG = "DialTrash"
    private const val DIR = "contact_trash"
    private const val META = "contact.json"
    private const val PHOTO = "photo.jpg"
    private const val WALLPAPER = "wallpaper.jpg"
    private const val MAX_AGE_DAYS = 30L

    private class SavedRawContact(
        val accountName: String?,
        val accountType: String?,
        val dataSet: String?,
        val starred: Boolean,
        val ringtone: String?,
        val rows: List<SavedDataRow>,
    )

    private fun root(context: Context) = File(context.filesDir, DIR)
    private fun entryDir(context: Context, id: String) = File(root(context), id)

    /**
     * Writes the contact into Trash. Returns the trash id, or null when the
     * backup could not be written - the caller must then not delete anything.
     */
    fun trash(context: Context, contactId: Long): String? = runCatching {
        val resolver = context.contentResolver
        val raws = readRawContacts(context, contactId)
        if (raws.isEmpty()) return@runCatching null

        val id = UUID.randomUUID().toString()
        val dir = entryDir(context, id)
        if (!dir.mkdirs()) return@runCatching null

        val wallpaper = CallWallpaperStore.read(context, contactId)
        val wallpaperSynced = CallWallpaperStore.isSynced(context, contactId)
        if (wallpaper != null) File(dir, WALLPAPER).writeBytes(wallpaper)

        val allRows = raws.flatMap { it.rows }
        val name = ContactDataCodec.textValue(allRows, StructuredName.CONTENT_ITEM_TYPE, StructuredName.DISPLAY_NAME)
            ?: ContactDataCodec.textValue(allRows, StructuredName.CONTENT_ITEM_TYPE, StructuredName.GIVEN_NAME)
            ?: ""
        val number = allRows.firstOrNull { it.mimeType == Phone.CONTENT_ITEM_TYPE }
            ?.columns?.get(Phone.NUMBER)
            ?.let { (it as? SavedValue.Text)?.value }
            ?: ""
        val photo = allRows.firstNotNullOfOrNull { row ->
            row.columns[android.provider.ContactsContract.CommonDataKinds.Photo.PHOTO]
                ?.let { (it as? SavedValue.Blob)?.value }
        }
        if (photo != null) File(dir, PHOTO).writeBytes(photo)

        val meta = JSONObject().apply {
            put("id", id)
            put("contactId", contactId)
            put("deletedAt", System.currentTimeMillis())
            put("name", name)
            put("number", number)
            put("wallpaperSynced", wallpaperSynced)
            put("rawContacts", rawsToJson(raws))
        }
        // Meta is written last: a directory without it is an incomplete backup.
        File(dir, META).writeText(meta.toString())
        Log.i(TAG, "Saved contact $contactId to trash $id (${raws.size} raw contacts)")
        id
    }.onFailure { Log.e(TAG, "Could not back up contact $contactId", it) }.getOrNull()

    fun entries(context: Context): List<TrashEntry> {
        val dirs = root(context).listFiles().orEmpty().filter { it.isDirectory }
        return dirs.mapNotNull { dir ->
            val meta = readMeta(dir) ?: return@mapNotNull null
            TrashEntry(
                id = meta.optString("id").ifBlank { dir.name },
                contactId = meta.optLong("contactId"),
                name = meta.optString("name"),
                number = meta.optString("number"),
                deletedAt = meta.optLong("deletedAt"),
                photoFile = File(dir, PHOTO).takeIf { it.exists() },
            )
        }.sortedByDescending { it.deletedAt }
    }

    /**
     * Recreates the contact in its original account and reattaches its
     * wallpaper and sync flag to the resulting contact id. Returns the id.
     */
    fun restore(context: Context, id: String): Long? = runCatching {
        val dir = entryDir(context, id)
        val meta = readMeta(dir) ?: return@runCatching null
        val resolver = context.contentResolver
        val raws = rawsFromJson(meta.optJSONArray("rawContacts") ?: JSONArray())
        if (raws.isEmpty()) return@runCatching null

        var firstRawId: Long? = null
        raws.forEach { raw ->
            val values = ContentValues().apply {
                if (!raw.accountType.isNullOrBlank()) {
                    put(RawContacts.ACCOUNT_NAME, raw.accountName)
                    put(RawContacts.ACCOUNT_TYPE, raw.accountType)
                }
                raw.dataSet?.let { put(RawContacts.DATA_SET, it) }
                put(RawContacts.STARRED, if (raw.starred) 1 else 0)
                raw.ringtone?.let { put(RawContacts.CUSTOM_RINGTONE, it) }
            }
            val uri = resolver.insert(RawContacts.CONTENT_URI, values) ?: return@forEach
            val rawId = ContentUris.parseId(uri)
            if (firstRawId == null) firstRawId = rawId
            ContactDataCodec.writeRows(resolver, rawId, raw.rows)
        }
        val rawId = firstRawId ?: return@runCatching null
        val contactId = resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(RawContacts.CONTACT_ID),
            "${RawContacts._ID} = ?",
            arrayOf(rawId.toString()),
            null,
        )?.use { if (it.moveToFirst()) it.getLong(0) else null } ?: return@runCatching null

        val wallpaper = File(dir, WALLPAPER).takeIf { it.exists() }?.readBytes()
        if (wallpaper != null) {
            CallWallpaperStore.save(context, contactId, wallpaper)
            CallWallpaperStore.setSynced(context, contactId, meta.optBoolean("wallpaperSynced"))
        }
        dir.deleteRecursively()
        Log.i(TAG, "Restored trash $id as contact $contactId")
        contactId
    }.onFailure { Log.e(TAG, "Could not restore trash $id", it) }.getOrNull()

    fun deleteForever(context: Context, id: String): Boolean =
        entryDir(context, id).deleteRecursively()

    /** Deletes entries kept for more than 30 days. */
    fun purge(context: Context) {
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(MAX_AGE_DAYS)
        root(context).listFiles().orEmpty().forEach { dir ->
            val deletedAt = readMeta(dir)?.optLong("deletedAt")?.takeIf { it > 0 } ?: dir.lastModified()
            if (deletedAt < cutoff) {
                if (dir.deleteRecursively()) Log.i(TAG, "Purged trash ${dir.name}")
            }
        }
    }

    private fun readMeta(dir: File): JSONObject? = runCatching {
        val file = File(dir, META)
        if (file.exists()) JSONObject(file.readText()) else null
    }.getOrNull()

    private fun readRawContacts(context: Context, contactId: Long): List<SavedRawContact> {
        val resolver = context.contentResolver
        val raws = mutableListOf<SavedRawContact>()
        resolver.query(
            RawContacts.CONTENT_URI,
            arrayOf(
                RawContacts._ID,
                RawContacts.ACCOUNT_NAME,
                RawContacts.ACCOUNT_TYPE,
                RawContacts.DATA_SET,
                RawContacts.STARRED,
                RawContacts.CUSTOM_RINGTONE,
            ),
            "${RawContacts.CONTACT_ID} = ? AND ${RawContacts.DELETED} = 0",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val rawId = cursor.getLong(0)
                raws += SavedRawContact(
                    accountName = cursor.getString(1),
                    accountType = cursor.getString(2),
                    dataSet = cursor.getString(3),
                    starred = cursor.getInt(4) != 0,
                    ringtone = cursor.getString(5),
                    rows = ContactDataCodec.readRows(resolver, rawId),
                )
            }
        }
        return raws
    }

    private fun rawsToJson(raws: List<SavedRawContact>): JSONArray = JSONArray().apply {
        raws.forEach { raw ->
            put(
                JSONObject().apply {
                    put("accountName", raw.accountName)
                    put("accountType", raw.accountType)
                    put("dataSet", raw.dataSet)
                    put("starred", raw.starred)
                    put("ringtone", raw.ringtone)
                    put("rows", ContactDataCodec.rowsToJson(raw.rows))
                },
            )
        }
    }

    private fun rawsFromJson(array: JSONArray): List<SavedRawContact> = buildList {
        for (index in 0 until array.length()) {
            val raw = array.getJSONObject(index)
            add(
                SavedRawContact(
                    accountName = raw.optString("accountName").takeIf { raw.has("accountName") && !raw.isNull("accountName") },
                    accountType = raw.optString("accountType").takeIf { raw.has("accountType") && !raw.isNull("accountType") },
                    dataSet = raw.optString("dataSet").takeIf { raw.has("dataSet") && !raw.isNull("dataSet") },
                    starred = raw.optBoolean("starred"),
                    ringtone = raw.optString("ringtone").takeIf { raw.has("ringtone") && !raw.isNull("ringtone") },
                    rows = ContactDataCodec.rowsFromJson(raw.optJSONArray("rows") ?: JSONArray()),
                ),
            )
        }
    }
}
