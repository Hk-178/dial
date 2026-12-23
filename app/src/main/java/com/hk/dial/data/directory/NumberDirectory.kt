package com.hk.dial.data.directory

import android.content.Context
import com.hk.dial.data.calllog.CallLogEntry
import com.hk.dial.data.calllog.CallLogRepository
import com.hk.dial.data.contacts.Contact
import com.hk.dial.data.contacts.ContactsRepository
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.phoneCountryIsos
import com.hk.dial.util.phoneMatchKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Contacts and call-log entries cached together and indexed by their E.164 key,
 * so a saved number and a dialled number match even when they are written in
 * different formats. Numbers are interpreted with the country of the SIM that
 * handled the call, falling back to the network country and then the locale.
 */
data class NumberDirectorySnapshot(
    val contacts: List<Contact> = emptyList(),
    val entries: List<CallLogEntry> = emptyList(),
    val defaultCountryIso: String = "",
    val contactsByKey: Map<String, Contact> = emptyMap(),
    val entriesByKey: Map<String, List<CallLogEntry>> = emptyMap(),
) {
    fun contactFor(number: String?, countryIso: String = defaultCountryIso): Contact? {
        if (number.isNullOrBlank()) return null
        val country = countryIso.ifBlank { defaultCountryIso }
        return contactsByKey[phoneMatchKey(number, country)]
            ?: contactsByKey[phoneMatchKey(number, defaultCountryIso)]
    }

    fun entriesFor(numbers: Collection<String>, countryIso: String = defaultCountryIso): List<CallLogEntry> {
        val country = countryIso.ifBlank { defaultCountryIso }
        val keys = numbers.asSequence()
            .filter { it.isNotBlank() }
            .flatMap { sequenceOf(phoneMatchKey(it, country), phoneMatchKey(it, defaultCountryIso)) }
            .filter { it.isNotEmpty() }
            .toSet()
        if (keys.isEmpty()) return emptyList()
        return keys.asSequence()
            .flatMap { entriesByKey[it].orEmpty().asSequence() }
            .distinctBy { it.id }
            .sortedByDescending { it.date }
            .toList()
    }
}

class NumberDirectory private constructor(appContext: Context) {
    private val context = appContext.applicationContext
    private val contactsRepository = ContactsRepository.get(context)
    private val callLogRepository = CallLogRepository.get(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _snapshot = MutableStateFlow(
        NumberDirectorySnapshot(defaultCountryIso = phoneCountryIso(context)),
    )
    val snapshot: StateFlow<NumberDirectorySnapshot> = _snapshot.asStateFlow()

    /** Full-history cache for number lookups outside the paged Recents list. */
    @Volatile
    private var fullHistory: List<CallLogEntry>? = null

    init {
        scope.launch {
            combine(contactsRepository.contacts, callLogRepository.entries) { contacts, entries ->
                fullHistory = null
                buildSnapshot(contacts, entries)
            }.collect { _snapshot.value = it }
        }
        contactsRepository.requestRefresh()
        callLogRepository.requestRefresh()
    }

    fun contactFor(number: String?, countryIso: String = _snapshot.value.defaultCountryIso): Contact? =
        _snapshot.value.contactFor(number, countryIso)

    fun nameFor(number: String?, countryIso: String = _snapshot.value.defaultCountryIso): String? =
        contactFor(number, countryIso)?.name?.takeIf { it.isNotBlank() }

    fun photoFor(number: String?, countryIso: String = _snapshot.value.defaultCountryIso): String? =
        contactFor(number, countryIso)?.photoUri

    fun entriesFor(numbers: Collection<String>, countryIso: String = _snapshot.value.defaultCountryIso): List<CallLogEntry> =
        _snapshot.value.entriesFor(numbers, countryIso)

    /**
     * Returns at most [limit] most recent calls across every number of a contact,
     * reading the call log in small date-ordered pages so the info page never
     * materialises a long history before composing its rows.
     */
    suspend fun recentHistoryFor(
        numbers: Collection<String>,
        countryIso: String = _snapshot.value.defaultCountryIso,
        limit: Int = 5,
        excludeIds: Set<Long> = emptySet(),
    ): List<CallLogEntry> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val cached = fullHistory
        if (cached != null) {
            return@withContext filterHistory(cached, numbers, countryIso, limit, excludeIds)
        }
        val matches = historyMatcher(numbers, countryIso) ?: return@withContext emptyList()
        val found = ArrayList<CallLogEntry>(limit)
        val seen = HashSet<Long>()
        var offset = 0
        while (found.size < limit && offset < HISTORY_LIMIT) {
            val page = callLogRepository.query(HISTORY_PAGE_SIZE, offset)
            if (page.isEmpty()) break
            for (entry in page) {
                if (entry.id !in excludeIds && seen.add(entry.id) && matches(entry)) {
                    found.add(entry)
                    if (found.size == limit) break
                }
            }
            offset += page.size
            if (page.size < HISTORY_PAGE_SIZE) break
        }
        found.sortedByDescending { it.date }
    }

    private fun historyMatcher(
        numbers: Collection<String>,
        countryIso: String = _snapshot.value.defaultCountryIso,
    ): ((CallLogEntry) -> Boolean)? {
        val country = countryIso.ifBlank { _snapshot.value.defaultCountryIso }
        // Entries were keyed with the SIM that handled each call, so try every
        // country this device can have produced a number in.
        val countries = (phoneCountryIsos(context) + listOf(country, _snapshot.value.defaultCountryIso))
            .filter { it.isNotBlank() }
            .distinct()
        val keys = numbers.asSequence()
            .filter { it.isNotBlank() }
            .flatMap { number -> countries.asSequence().map { phoneMatchKey(number, it) } }
            .filter { it.isNotEmpty() }
            .toSet()
        if (keys.isEmpty()) return null
        return { entry -> entry.matchKey in keys || phoneMatchKey(entry.number, country) in keys }
    }

    private fun filterHistory(
        all: List<CallLogEntry>,
        numbers: Collection<String>,
        countryIso: String,
        limit: Int,
        excludeIds: Set<Long>,
    ): List<CallLogEntry> {
        val matches = historyMatcher(numbers, countryIso) ?: return emptyList()
        return all.asSequence()
            .filter { it.id !in excludeIds && matches(it) }
            .distinctBy { it.id }
            .sortedByDescending { it.date }
            .take(limit)
            .toList()
    }

    private fun buildSnapshot(
        contacts: List<Contact>,
        entries: List<CallLogEntry>,
    ): NumberDirectorySnapshot {
        val defaultCountry = phoneCountryIso(context)
        val countries = phoneCountryIsos(context)
        val contactsByKey = LinkedHashMap<String, Contact>()
        contacts.forEach { contact ->
            contact.numbers.forEach { number ->
                countries.forEach { country ->
                    val key = phoneMatchKey(number, country)
                    if (key.isNotEmpty()) contactsByKey.putIfAbsent(key, contact)
                }
            }
        }
        val entriesByKey = entries
            .groupBy { it.matchKey.ifBlank { phoneMatchKey(it.number, it.countryIso.ifBlank { defaultCountry }) } }
            .filterKeys { it.isNotEmpty() }
        return NumberDirectorySnapshot(
            contacts = contacts,
            entries = entries,
            defaultCountryIso = defaultCountry,
            contactsByKey = contactsByKey,
            entriesByKey = entriesByKey,
        )
    }

    companion object {
        private const val HISTORY_LIMIT = 1000
        private const val HISTORY_PAGE_SIZE = 100

        @Volatile
        private var instance: NumberDirectory? = null

        fun get(context: Context): NumberDirectory {
            return instance ?: synchronized(this) {
                instance ?: NumberDirectory(context.applicationContext).also { instance = it }
            }
        }
    }
}
