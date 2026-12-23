package com.hk.dial.ui.keypad

import com.hk.dial.data.contacts.Contact
import com.hk.dial.search.ContactSearch
import java.util.Locale

data class T9Match(
    val contact: Contact,
    val number: String,
    val score: Int,
)

/** Keypad-facing adapter over the shared [ContactSearch]. */
class T9Index(
    private val contacts: List<Contact>,
    private val countryIso: String = Locale.getDefault().country,
) {
    fun search(query: String, limit: Int = 20): List<T9Match> =
        ContactSearch.search(contacts, query, limit, countryIso).map {
            T9Match(contact = it.contact, number = it.number, score = it.score)
        }
}
