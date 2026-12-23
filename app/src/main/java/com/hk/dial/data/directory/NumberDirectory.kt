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
     * Reads past the paged call list so the info page can show the complete
     * history for every number of a contact, not just the first page.
     */
    suspend fun fullHistoryFor(
        numbers: Collection<String>,
        countryIso: String = _snapshot.value.defaultCountryIso,
    ): List<CallLogEntry> = withContext(Dispatchers.IO) {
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
        if (keys.isEmpty()) return@withContext emptyList()
        val all = fullHistory
            ?: callLogRepository.queryRecent(HISTORY_LIMIT).also { fullHistory = it }
        all.asSequence()
            .filter { entry ->
                entry.matchKey in keys || phoneMatchKey(entry.number, country) in keys
            }
            .distinctBy { it.id }
            .sortedByDescending { it.date }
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

        @Volatile
        private var instance: NumberDirectory? = null

        fun get(context: Context): NumberDirectory {
            return instance ?: synchronized(this) {
                instance ?: NumberDirectory(context.applicationContext).also { instance = it }
            }
        }
    }
}
