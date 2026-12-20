package com.hk.dial.data.calllog

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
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

    fun observeChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.onStart { emit(Unit) }.conflate()

    suspend fun query(limit: Int, offset: Int): List<CallLogEntry> = withContext(Dispatchers.IO) {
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
                null,
                null,
                "${CallLog.Calls.DATE} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(CallLog.Calls._ID)
                val numberCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val nameCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val photoCol = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_PHOTO_URI)
                val typeCol = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durationCol = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val locationCol = cursor.getColumnIndexOrThrow(CallLog.Calls.GEOCODED_LOCATION)
                val presentationCol = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER_PRESENTATION)
                val readCol = cursor.getColumnIndexOrThrow(CallLog.Calls.IS_READ)
                val featuresCol = cursor.getColumnIndexOrThrow(CallLog.Calls.FEATURES)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberCol).orEmpty()
                    entries += CallLogEntry(
                        id = cursor.getLong(idCol),
                        number = number,
                        normalizedNumber = normalizePhoneNumber(number),
                        name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() },
                        photoUri = cursor.getString(photoCol)?.takeIf { it.isNotBlank() },
                        type = cursor.getInt(typeCol),
                        date = cursor.getLong(dateCol),
                        duration = cursor.getLong(durationCol),
                        geocodedLocation = cursor.getString(locationCol)?.takeIf { it.isNotBlank() },
                        presentation = cursor.getInt(presentationCol),
                        isRead = cursor.getInt(readCol) == 1,
                        features = cursor.getInt(featuresCol),
                    )
                }
            }
        }
        entries
    }

    suspend fun deleteByIds(ids: List<Long>): Int = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext 0
        val placeholders = ids.joinToString(",") { "?" }
        runCatching {
            resolver.delete(
                CallLog.Calls.CONTENT_URI,
                "${CallLog.Calls._ID} IN ($placeholders)",
                ids.map { it.toString() }.toTypedArray(),
            )
        }.getOrDefault(0)
    }
}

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
