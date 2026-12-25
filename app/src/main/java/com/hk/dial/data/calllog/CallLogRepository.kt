package com.hk.dial.data.calllog

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import com.hk.dial.util.normalizePhoneNumber
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.phoneMatchKey
import com.hk.dial.util.sameNumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class CallLogRepository private constructor(appContext: Context) {
    private val context = appContext.applicationContext
    private val resolver: ContentResolver get() = context.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _entries = MutableStateFlow<List<CallLogEntry>>(emptyList())
    val entries: StateFlow<List<CallLogEntry>> = _entries.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _endReached = MutableStateFlow(false)
    val endReached: StateFlow<Boolean> = _endReached.asStateFlow()

    private val _missedNewCount = MutableStateFlow(0)
    val missedNewCount: StateFlow<Int> = _missedNewCount.asStateFlow()

    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val loadMutex = Mutex()

    @Volatile
    private var observer: ContentObserver? = null

    private val pageSize = 100
    private var loadedCount = 0

    init {
        ensureObserver()
        scope.launch {
            refreshRequests.collectLatest {
                _loading.value = _entries.value.isEmpty()
                val (loaded, missedCount) = runCatching {
                    withContext(Dispatchers.IO) {
                        val limit = maxOf(pageSize, loadedCount)
                        val page = queryPage(limit, 0, null, null)
                        page to queryMissedNewCount()
                    }
                }.getOrDefault(null to null)
                if (loaded != null) {
                    _entries.value = loaded
                    loadedCount = loaded.size
                    _endReached.value = loaded.size < maxOf(pageSize, loadedCount)
                }
                if (missedCount != null) _missedNewCount.value = missedCount
                _loading.value = false
            }
        }
        requestRefresh()
    }

    fun requestRefresh() {
        refreshRequests.tryEmit(Unit)
    }

    fun observeChanges() = entries // compatibility not needed much; keep simple

    suspend fun loadMore() {
        loadMutex.withLock {
            if (_loading.value || _endReached.value) return
            _loading.value = true
            val more = runCatching {
                withContext(Dispatchers.IO) { queryPage(pageSize, _entries.value.size, null, null) }
            }.getOrDefault(emptyList())
            if (more.isEmpty()) {
                _endReached.value = true
            } else {
                _entries.value = _entries.value + more
                loadedCount = _entries.value.size
                if (more.size < pageSize) _endReached.value = true
            }
            _loading.value = false
        }
    }

    suspend fun query(limit: Int, offset: Int): List<CallLogEntry> = withContext(Dispatchers.IO) {
        queryPage(limit, offset, null, null)
    }

    /** Recent entries for read-only screens that need history beyond the paged list. */
    suspend fun queryRecent(limit: Int): List<CallLogEntry> = withContext(Dispatchers.IO) {
        queryPage(limit, 0, null, null)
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
        val defaultCountry = phoneCountryIso(context)
        return queryPage(200, 0, null, null)
            .filter { sameNumber(it.number, number, it.countryIso.ifBlank { defaultCountry }) }
            .take(limit)
    }

    private fun ensureObserver() {
        if (observer != null) return
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                requestRefresh()
            }
        }
        runCatching {
            resolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, contentObserver)
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contentObserver)
        }
        observer = contentObserver
    }

    private fun queryPage(
        limit: Int,
        offset: Int,
        selection: String?,
        selectionArgs: Array<String>?,
    ): List<CallLogEntry> {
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
            CallLog.Calls.NEW,
            CallLog.Calls.FEATURES,
            CallLog.Calls.PHONE_ACCOUNT_ID,
            CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME,
        )
        val entries = mutableListOf<CallLogEntry>()
        val defaultCountry = phoneCountryIso(context)
        val countryByAccount = HashMap<PhoneAccountHandle, String>()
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
                val newCol = cursor.getColumnIndex(CallLog.Calls.NEW)
                val featuresCol = cursor.getColumnIndex(CallLog.Calls.FEATURES)
                val accountIdCol = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
                val accountComponentCol = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME)
                while (cursor.moveToNext()) {
                    val number = cursor.getStringOrNull(numberCol).orEmpty()
                    val component = cursor.getStringOrNull(accountComponentCol)
                        ?.let { ComponentName.unflattenFromString(it) }
                    val accountId = cursor.getStringOrNull(accountIdCol)
                    val account = if (component != null && accountId != null) {
                        PhoneAccountHandle(component, accountId)
                    } else {
                        null
                    }
                    val country = if (account == null) {
                        defaultCountry
                    } else {
                        countryByAccount.getOrPut(account) { phoneCountryIso(context, account) }
                    }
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
                        countryIso = country,
                        matchKey = phoneMatchKey(number, country),
                        isNew = cursor.getIntOrDefault(newCol, 0) == 1,
                    )
                }
            }
        }
        return entries
    }

    /** Removes every call log entry; returns how many rows were deleted. */
    suspend fun deleteAll(): Int = withContext(Dispatchers.IO) {
        val deleted = runCatching {
            resolver.delete(CallLog.Calls.CONTENT_URI, null, null)
        }.getOrDefault(0)
        if (deleted > 0) requestRefresh()
        deleted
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
        if (deleted > 0) requestRefresh()
        deleted
    }

    fun markMissedNewAsRead() {
        scope.launch {
            val updated = runCatching {
                withContext(Dispatchers.IO) {
                    val values = android.content.ContentValues().apply {
                        put(CallLog.Calls.IS_READ, 1)
                        put(CallLog.Calls.NEW, 0)
                    }
                    resolver.update(
                        CallLog.Calls.CONTENT_URI,
                        values,
                        "${CallLog.Calls.NEW} = 1 AND (${CallLog.Calls.TYPE} = ? OR ${CallLog.Calls.TYPE} = ?)",
                        arrayOf(
                            CallLog.Calls.MISSED_TYPE.toString(),
                            CallLog.Calls.REJECTED_TYPE.toString(),
                        ),
                    )
                }
            }.getOrDefault(0)
            if (updated > 0) requestRefresh() else _missedNewCount.value = 0
        }
    }

    private fun queryMissedNewCount(): Int {
        val projection = arrayOf(CallLog.Calls._ID)
        val selection = "${CallLog.Calls.NEW} = 1 AND (${CallLog.Calls.TYPE} = ? OR ${CallLog.Calls.TYPE} = ?)"
        val args = arrayOf(CallLog.Calls.MISSED_TYPE.toString(), CallLog.Calls.REJECTED_TYPE.toString())
        return runCatching {
            resolver.query(CallLog.Calls.CONTENT_URI, projection, selection, args, null)?.use { it.count } ?: 0
        }.getOrDefault(0)
    }

    companion object {
        @Volatile
        private var instance: CallLogRepository? = null

        fun get(context: Context): CallLogRepository {
            return instance ?: synchronized(this) {
                instance ?: CallLogRepository(context.applicationContext).also { instance = it }
            }
        }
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
            key = "${current.matchKey.ifBlank { current.number }}|${current.type}|${current.date}|${ids.first()}",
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
            countryIso = current.countryIso,
        )
    }

    for (index in 1 until entries.size) {
        val next = entries[index]
        val country = current.countryIso.ifBlank { next.countryIso }
        val same = sameNumber(current.number, next.number, country)
        if (same && current.type == next.type) {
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
