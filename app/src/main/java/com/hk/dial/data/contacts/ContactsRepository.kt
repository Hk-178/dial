package com.hk.dial.data.contacts

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import com.hk.dial.util.phoneCountryIso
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

    init {
        ensureObserver()
        scope.launch {
            refreshRequests.collectLatest {
                val loaded = runCatching { withContext(Dispatchers.IO) { queryAll() } }.getOrDefault(null)
                if (loaded != null) _contacts.value = loaded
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
            val loaded = withContext(Dispatchers.IO) { queryAll() }
            _contacts.value = loaded
            loaded
        }
    }

    fun getById(id: Long): Contact? = _contacts.value.firstOrNull { it.id == id }

    fun findByNumber(number: String): Contact? {
        if (number.isBlank()) return null
        val country = phoneCountryIso(context)
        return _contacts.value.firstOrNull { contact ->
            contact.numbers.any { sameNumber(it, number, country) }
        }
    }

    private fun ensureObserver() {
        if (observer != null) return
        val contentObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean, uri: Uri?) {
                requestRefresh()
            }
        }
        runCatching {
            resolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, contentObserver)
            resolver.registerContentObserver(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, true, contentObserver)
        }
        observer = contentObserver
    }

    private fun queryAll(): List<Contact> {
        val numbersByContact = loadPhoneNumbers()
        val contacts = mutableListOf<Contact>()
        val projection = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_URI,
            ContactsContract.Contacts.STARRED,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
        )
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
                while (cursor.moveToNext()) {
                    val id = if (idCol >= 0) cursor.getLong(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val numbers = numbersByContact[id].orEmpty()
                    if (name.isBlank() && numbers.isEmpty()) continue
                    contacts += Contact(
                        id = id,
                        lookupKey = if (lookupCol >= 0) cursor.getString(lookupCol) else null,
                        name = name.ifBlank { numbers.firstOrNull().orEmpty() },
                        numbers = numbers,
                        photoUri = if (photoCol >= 0) cursor.getString(photoCol) else null,
                        starred = starredCol >= 0 && cursor.getInt(starredCol) == 1,
                    )
                }
            }
        }
        return contacts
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
