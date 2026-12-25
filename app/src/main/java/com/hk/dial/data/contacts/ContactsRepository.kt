package com.hk.dial.data.contacts

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.phoneCountryIsos
import com.hk.dial.util.phoneMatchKey
import com.hk.dial.util.sameNumber
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class ContactsRepository private constructor(appContext: Context) {
    private val context = appContext.applicationContext
    private val resolver get() = context.contentResolver
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contacts: StateFlow<List<Contact>> = _contacts.asStateFlow()

    private val refreshRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val loadMutex = Mutex()

    @Volatile
    private var observer: ContentObserver? = null
    private var observerRefreshJob: Job? = null

    @Volatile
    private var numberIndex: Map<String, Long> = emptyMap()

    private val cacheFile: File get() = File(context.filesDir, "contacts_cache.json")

    @Volatile
    private var cachedRecords: List<ContactRecord>? = null
    @Volatile
    private var lastSyncTimestamp: Long = 0L

    private data class ContactRecord(
        val id: Long,
        val lookupKey: String?,
        val name: String,
        val numbers: List<String>,
        val photoUri: String?,
        val starred: Boolean,
        val lastUpdated: Long,
    ) {
        fun toContact() = Contact(id, lookupKey, name, numbers, photoUri, starred)
    }

    init {
        ensureObserver()
        scope.launch {
            refreshRequests.collectLatest {
                val loaded = runCatching { withContext(Dispatchers.IO) { loadOrUpdate() } }.getOrDefault(null)
                if (loaded != null) {
                    cachedRecords = loaded
                    _contacts.value = loaded.map { it.toContact() }
                    numberIndex = buildNumberIndex(_contacts.value)
                }
            }
        }
        requestRefresh()
    }

    fun requestRefresh() {
        refreshRequests.tryEmit(Unit)
    }

    /**
     * Compatibility helper. Returns the current flow value if already loaded, otherwise loads once.
     */
    suspend fun loadAll(): List<Contact> {
        val current = _contacts.value
        if (current.isNotEmpty()) return current
        return loadMutex.withLock {
            val again = _contacts.value
            if (again.isNotEmpty()) return@withLock again
            val loaded = withContext(Dispatchers.IO) { loadOrUpdate() }
            cachedRecords = loaded
            _contacts.value = loaded.map { it.toContact() }
            numberIndex = buildNumberIndex(_contacts.value)
            _contacts.value
        }
    }

    fun getById(id: Long): Contact? = _contacts.value.firstOrNull { it.id == id }

    fun findByNumber(number: String): Contact? {
        if (number.isBlank()) return null
        val country = phoneCountryIso(context)
        val key = phoneMatchKey(number, country)
        if (key.isNotBlank()) {
            val id = numberIndex[key]
            if (id != null) {
                val byId = _contacts.value.firstOrNull { it.id == id }
                if (byId != null) return byId
            }
        }
        return _contacts.value.firstOrNull { contact ->
            contact.numbers.any { sameNumber(it, number, country) }
        }
    }

    private fun ensureObserver() {
        if (observer != null) return
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                observerRefreshJob?.cancel()
                observerRefreshJob = scope.launch {
                    delay(300)
                    requestRefresh()
                }
            }
        }
        runCatching {
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contentObserver)
            resolver.registerContentObserver(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, true, contentObserver)
        }
        observer = contentObserver
    }

    private fun loadOrUpdate(): List<ContactRecord> {
        val existing = cachedRecords ?: readCache()
        val result = if (existing == null) {
            fullReload()
        } else {
            runCatching { incrementalUpdate(existing) }.getOrElse { fullReload() }
        }
        saveCache(result.first, result.second)
        lastSyncTimestamp = result.second
        return result.first
    }

    private fun fullReload(): Pair<List<ContactRecord>, Long> {
        val numbersByContact = loadPhoneNumbers()
        val contacts = mutableListOf<ContactRecord>()
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_URI,
            ContactsContract.Contacts.STARRED,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
            ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP,
        )
        var maxUpdated = 0L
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
                val photoCol = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_URI)
                val starredCol = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
                val updatedCol = cursor.getColumnIndex(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val numbers = numbersByContact[id].orEmpty()
                    val updated = if (updatedCol >= 0) cursor.getLong(updatedCol) else 0L
                    if (updated > maxUpdated) maxUpdated = updated
                    if (name.isBlank() && numbers.isEmpty()) continue
                    contacts += ContactRecord(
                        id = id,
                        lookupKey = if (lookupCol >= 0) cursor.getString(lookupCol) else null,
                        name = name.ifBlank { numbers.firstOrNull().orEmpty() },
                        numbers = numbers,
                        photoUri = if (photoCol >= 0) cursor.getString(photoCol) else null,
                        starred = starredCol >= 0 && cursor.getInt(starredCol) == 1,
                        lastUpdated = updated,
                    )
                }
            }
        }.getOrElse { throw it }
        if (maxUpdated == 0L) maxUpdated = System.currentTimeMillis()
        return contacts to maxUpdated
    }

    private fun incrementalUpdate(existing: List<ContactRecord>): Pair<List<ContactRecord>, Long> {
        val since = lastSyncTimestamp.takeIf { it > 0L } ?: readCacheTimestamp() ?: return fullReload()
        val deletedIds = queryDeletedContactIds(since)
        val changed = queryChangedContacts(since)
        if (deletedIds.isEmpty() && changed.isEmpty()) {
            return existing to since
        }
        val byId = LinkedHashMap<Long, ContactRecord>(existing.size + changed.size)
        existing.forEach { byId[it.id] = it }
        deletedIds.forEach { byId.remove(it) }
        changed.forEach { record ->
            if (record.name.isBlank() && record.numbers.isEmpty()) byId.remove(record.id) else byId[record.id] = record
        }
        val maxUpdated = maxOf(since, changed.maxOfOrNull { it.lastUpdated } ?: since)
        val sorted = byId.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name.ifBlank { it.numbers.firstOrNull().orEmpty() } })
        return sorted to maxUpdated
    }

    private fun queryDeletedContactIds(since: Long): Set<Long> {
        val ids = linkedSetOf<Long>()
        val projection = arrayOf(ContactsContract.DeletedContacts.CONTACT_ID, ContactsContract.DeletedContacts.CONTACT_DELETED_TIMESTAMP)
        val selection = "${ContactsContract.DeletedContacts.CONTACT_DELETED_TIMESTAMP} > ?"
        val args = arrayOf(since.toString())
        resolver.query(ContactsContract.DeletedContacts.CONTENT_URI, projection, selection, args, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(ContactsContract.DeletedContacts.CONTACT_ID)
            while (cursor.moveToNext()) {
                if (idCol >= 0) ids += cursor.getLong(idCol)
            }
        }
        return ids
    }

    private fun queryChangedContacts(since: Long): List<ContactRecord> {
        val changed = mutableListOf<ContactRecord>()
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_URI,
            ContactsContract.Contacts.STARRED,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
            ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP,
        )
        val selection = "${ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP} > ?"
        val args = arrayOf(since.toString())
        resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            projection,
            selection,
            args,
            null,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(ContactsContract.Contacts._ID)
            val lookupCol = cursor.getColumnIndex(ContactsContract.Contacts.LOOKUP_KEY)
            val nameCol = cursor.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)
            val photoCol = cursor.getColumnIndex(ContactsContract.Contacts.PHOTO_URI)
            val starredCol = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
            val hasPhoneCol = cursor.getColumnIndex(ContactsContract.Contacts.HAS_PHONE_NUMBER)
            val updatedCol = cursor.getColumnIndex(ContactsContract.Contacts.CONTACT_LAST_UPDATED_TIMESTAMP)
            while (cursor.moveToNext()) {
                val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                val hasPhone = hasPhoneCol >= 0 && cursor.getInt(hasPhoneCol) > 0
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                val updated = if (updatedCol >= 0) cursor.getLong(updatedCol) else 0L
                val numbers = if (hasPhone) loadPhoneNumbersForContact(id) else emptyList()
                if (!hasPhone && name.isBlank()) {
                    // Deleted/emptied contact may still appear as changed; treat as removable.
                    changed += ContactRecord(id, null, "", emptyList(), null, false, updated)
                    continue
                }
                changed += ContactRecord(
                    id = id,
                    lookupKey = if (lookupCol >= 0) cursor.getString(lookupCol) else null,
                    name = name.ifBlank { numbers.firstOrNull().orEmpty() },
                    numbers = numbers,
                    photoUri = if (photoCol >= 0) cursor.getString(photoCol) else null,
                    starred = starredCol >= 0 && cursor.getInt(starredCol) == 1,
                    lastUpdated = updated,
                )
            }
        }
        return changed
    }

    private fun loadPhoneNumbersForContact(contactId: Long): List<String> {
        val numbers = mutableListOf<String>()
        val country = phoneCountryIso(context)
        val projection = arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER)
        resolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection,
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(contactId.toString()),
            null,
        )?.use { cursor ->
            val numCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            while (cursor.moveToNext()) {
                val clean = (if (numCol >= 0) cursor.getString(numCol).orEmpty() else "").trim()
                if (clean.isEmpty()) continue
                if (numbers.none { sameNumber(it, clean, country) }) numbers += clean
            }
        }
        return numbers
    }

    private fun loadPhoneNumbers(): Map<Long, List<String>> {
        val map = linkedMapOf<Long, MutableList<String>>()
        val country = phoneCountryIso(context)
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
                    if (list.none { sameNumber(it, clean, country) }) list += clean
                }
            }
        }
        return map
    }

    private fun buildNumberIndex(contacts: List<Contact>): Map<String, Long> {
        val defaultCountry = phoneCountryIso(context)
        val countries = phoneCountryIsos(context).ifEmpty { listOf(defaultCountry) }
        val index = HashMap<String, Long>(contacts.size * 2)
        contacts.forEach { contact ->
            contact.numbers.forEach { number ->
                countries.forEach { country ->
                    val key = phoneMatchKey(number, country)
                    if (key.isNotBlank()) index.putIfAbsent(key, contact.id)
                }
            }
        }
        return index
    }

    private fun readCache(): List<ContactRecord>? {
        val file = cacheFile
        if (!file.exists()) return null
        return runCatching {
            val root = JSONObject(file.readText())
            if (root.optInt("v") != 1) return null
            lastSyncTimestamp = root.optLong("lastSync", 0L)
            val arr = root.optJSONArray("contacts") ?: return null
            val out = ArrayList<ContactRecord>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val numbersArr = o.optJSONArray("numbers") ?: JSONArray()
                val numbers = ArrayList<String>(numbersArr.length())
                for (j in 0 until numbersArr.length()) {
                    val n = numbersArr.optString(j).orEmpty()
                    if (n.isNotBlank()) numbers += n
                }
                out += ContactRecord(
                    id = o.getLong("id"),
                    lookupKey = if (o.has("lookupKey") && !o.isNull("lookupKey")) o.optString("lookupKey") else null,
                    name = o.optString("name"),
                    numbers = numbers,
                    photoUri = if (o.has("photoUri") && !o.isNull("photoUri")) o.optString("photoUri") else null,
                    starred = o.optBoolean("starred", false),
                    lastUpdated = o.optLong("lastUpdated", 0L),
                )
            }
            out
        }.getOrNull()
    }

    private fun readCacheTimestamp(): Long? = runCatching {
        if (!cacheFile.exists()) return null
        val root = JSONObject(cacheFile.readText())
        root.optLong("lastSync", 0L).takeIf { it > 0L }
    }.getOrNull()

    private fun saveCache(contacts: List<ContactRecord>, lastSync: Long) {
        runCatching {
            val arr = JSONArray()
            contacts.forEach { c ->
                arr.put(JSONObject().apply {
                    put("id", c.id)
                    put("lookupKey", c.lookupKey)
                    put("name", c.name)
                    put("numbers", JSONArray(c.numbers))
                    put("photoUri", c.photoUri)
                    put("starred", c.starred)
                    put("lastUpdated", c.lastUpdated)
                })
            }
            val root = JSONObject().apply {
                put("v", 1)
                put("lastSync", lastSync)
                put("contacts", arr)
            }
            val tmp = File(cacheFile.parentFile, cacheFile.name + ".tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    companion object {
        @Volatile
        private var instance: ContactsRepository? = null

        fun get(context: Context): ContactsRepository {
            return instance ?: synchronized(this) {
                instance ?: ContactsRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
