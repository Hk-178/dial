package com.hk.dial.data.calllog

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.database.Cursor
import com.hk.dial.util.normalizePhoneNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

class CallLogRepository(private val context: Context) {
    private val resolver: ContentResolver get() = context.contentResolver

    companion object {
        @Volatile
        private var firstPageCache: List<CallLogEntry>? = null

        /** Last loaded first page, so re-entering Recents renders instantly. */
        fun cachedFirstPage(): List<CallLogEntry>? = firstPageCache

        fun invalidateCache() {
            firstPageCache = null
        }
    }

    fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                invalidateCache()
                trySend(Unit)
            }
        }
        runCatching {
            resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, observer)
        }.onFailure {
            trySend(Unit)
            close()
            return@callbackFlow
        }
        awaitClose { runCatching { resolver.unregisterContentObserver(observer) } }
    }.onStart { emit(Unit) }.conflate()

    suspend fun query(limit: Int, offset: Int): List<CallLogEntry> {
        val entries = queryPage(limit, offset, null, null)
        if (offset == 0) firstPageCache = entries
        return entries
    }

    /** Most recent number in the call log, regardless of incoming/outgoing direction. */
    suspend fun lastNumber(): String = withContext(Dispatchers.IO) {
        val cursor = runCatching {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER),
                null,
                null,
                "${CallLog.Calls.DATE} DESC",
            )
        }.getOrNull() ?: return@withContext ""
        cursor.use {
            val column = it.getColumnIndex(CallLog.Calls.NUMBER)
            if (column >= 0 && it.moveToFirst()) it.getString(column).orEmpty() else ""
        }
    }

    /** Previous calls with the same number, newest first (used by the call info page). */
    suspend fun queryForNumber(number: String, limit: Int = 4): List<CallLogEntry> {
        if (number.isBlank()) return emptyList()
        val direct = queryPage(limit, 0, "${CallLog.Calls.NUMBER} = ?", arrayOf(number))
        if (direct.isNotEmpty()) return direct
        val normalized = normalizePhoneNumber(number)
        if (normalized.isBlank()) return emptyList()
        return queryPage(200, 0, null, null)
            .filter { normalizePhoneNumber(it.number) == normalized }
            .take(limit)
    }

    private suspend fun queryPage(
        limit: Int,
        offset: Int,
        selection: String?,
        selectionArgs: Array<String>?,
    ): List<CallLogEntry> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.CACHED_PHOTO_URI,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.GEOCODED_LOCATION,
            CallLog.Calls.NUMBER_PRESENTATION,
            CallLog.Calls.IS_READ,
            CallLog.Calls.FEATURES,
        )
        val entries = mutableListOf<CallLogEntry>()
        val uri = CallLog.Calls.CONTENT_URI.buildUpon()
            .appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, limit.toString())
            .appendQueryParameter(CallLog.Calls.OFFSET_PARAM_KEY, offset.toString())
            .build()
        runCatching {
            resolver.query(
                uri,
                projection,
                selection,
                selectionArgs,
                "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(CallLog.Calls._ID)
                val numberCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
                val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
                val photoCol = cursor.getColumnIndex(CallLog.Calls.CACHED_PHOTO_URI)
                val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
                val durationCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
                val locationCol = cursor.getColumnIndex(CallLog.Calls.GEOCODED_LOCATION)
                val presentationCol = cursor.getColumnIndex(CallLog.Calls.NUMBER_PRESENTATION)
                val readCol = cursor.getColumnIndex(CallLog.Calls.IS_READ)
                val featuresCol = cursor.getColumnIndex(CallLog.Calls.FEATURES)
                while (cursor.moveToNext()) {
                    val number = cursor.getStringOrNull(numberCol).orEmpty()
                    entries += CallLogEntry(
                        id = cursor.getLongOrDefault(idCol, 0L),
                        number = number,
                        normalizedNumber = normalizePhoneNumber(number),
                        name = cursor.getStringOrNull(nameCol)?.takeIf { it.isNotBlank() },
                        photoUri = cursor.getStringOrNull(photoCol)?.takeIf { it.isNotBlank() },
                        type = cursor.getIntOrDefault(typeCol, CallLog.Calls.INCOMING_TYPE),
                        date = cursor.getLongOrDefault(dateCol, 0L),
                        duration = cursor.getLongOrDefault(durationCol, 0L),
                        geocodedLocation = cursor.getStringOrNull(locationCol)?.takeIf { it.isNotBlank() },
                        presentation = cursor.getIntOrDefault(presentationCol, CallLog.Calls.PRESENTATION_ALLOWED),
                        isRead = cursor.getIntOrDefault(readCol, 1) == 1,
                        features = cursor.getIntOrDefault(featuresCol, 0),
                    )
                }
            }
        }
        entries
    }

    suspend fun deleteByIds(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext 0
        val placeholders = ids.joinToString(",") { "?" }
        val deleted = runCatching {
            resolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} IN ($placeholders)",
                ids.map { it.toString() }.toTypedArray(),
            )
        }.getOrDefault(0)
        if (deleted > 0) invalidateCache()
        deleted
    }
}

private fun Cursor.getStringOrNull(index: Int): String? =
    if (index >= 0 && !isNull(index)) getString(index) else null

private fun Cursor.getIntOrDefault(index: Int, default: Int): Int =
    if (index >= 0 && !isNull(index)) getInt(index) else default

private fun Cursor.getLongOrDefault(index: Int, default: Long): Long =
    if (index >= 0 && !isNull(index)) getLong(index) else default

fun groupCalls(entries: List<CallLogEntry>): List<CallGroup> {
    if (entries.isEmpty()) return emptyList()
    val groups = mutableListOf<CallGroup>()
    var current = entries.first()
    var count = 1
    val ids = mutableListOf(current.id)

    fun flush() {
        groups += CallGroup(
            key = "${current.normalizedNumber.ifBlank { current.number }}|${current.type}|${current.date}|${ids.first()}",
            number = current.number,
            name = current.name,
            photoUri = current.photoUri,
            type = current.type,
            date = current.date,
            duration = current.duration,
            count = count,
            geocodedLocation = current.geocodedLocation,
            isVideo = current.isVideo,
            isWifi = current.isWifi,
            isHd = current.isHd,
            entryIds = ids.toList(),
        )
    }

    for (index in 1 until entries.size) {
        val next = entries[index]
        val sameNumber = when {
            current.normalizedNumber.isNotBlank() && next.normalizedNumber.isNotBlank() ->
                current.normalizedNumber == next.normalizedNumber
            else -> current.number == next.number
        }
        if (sameNumber && current.type == next.type) {
            count++
            ids += next.id
            if (next.name != null && current.name == null) current = current.copy(name = next.name, photoUri = next.photoUri ?: current.photoUri)
        } else {
            flush()
            current = next
            count = 1
            ids.clear()
            ids += next.id
        }
    }
    flush()
    return groups
}
