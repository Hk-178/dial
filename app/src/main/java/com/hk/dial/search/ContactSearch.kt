package com.hk.dial.search

import com.hk.dial.data.contacts.Contact
import java.text.Normalizer
import java.util.Locale

/** A contact matched by [ContactSearch], with the number to dial and a rank score. */
data class ContactMatch(
    val contact: Contact,
    val number: String,
    val score: Int,
)

/**
 * The single search implementation used by the keypad (T9), the Contacts list and
 * the "Search for" flow. Lower score = better match.
 *
 * Rules:
 * - numbers are only matched when the query has no letters;
 * - every contact is scored, then results are sorted, then limited (one per contact);
 * - rank: number prefix (ignoring +91 / leading 0) < name or word prefix < initials
 *   < number substring of 3+ digits;
 * - names match literally (accents stripped) for letter queries and via T9 digits
 *   for digit queries; mid-word name matches are dropped.
 */
object ContactSearch {
    private const val SCORE_NUMBER_PREFIX = 0
    private const val SCORE_NAME_PREFIX = 100
    private const val SCORE_WORD_PREFIX = 101
    private const val SCORE_INITIALS = 110
    private const val SCORE_NUMBER_SUBSTRING = 120

    private val T9Map = mapOf(
        'a' to "2", 'b' to "2", 'c' to "2",
        'd' to "3", 'e' to "3", 'f' to "3",
        'g' to "4", 'h' to "4", 'i' to "4",
        'j' to "5", 'k' to "5", 'l' to "5",
        'm' to "6", 'n' to "6", 'o' to "6",
        'p' to "7", 'q' to "7", 'r' to "7", 's' to "7",
        't' to "8", 'u' to "8", 'v' to "8",
        'w' to "9", 'x' to "9", 'y' to "9", 'z' to "9",
    )

    fun search(contacts: List<Contact>, query: String, limit: Int = 20): List<ContactMatch> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()
        val hasLetters = trimmed.any { it.isLetter() }
        val folded = fold(trimmed)
        val t9Query = t9Digits(folded)
        val digits = trimmed.filter { it.isDigit() }
        val numberQuery = digitsKey(digits)
        val matches = ArrayList<ContactMatch>(contacts.size)
        for (contact in contacts) {
            val match = matchContact(contact, hasLetters, folded, t9Query, numberQuery) ?: continue
            matches += match
        }
        return matches
            .sortedWith(compareBy<ContactMatch> { it.score }.thenBy { fold(it.contact.name) })
            .take(limit)
    }

    private fun matchContact(
        contact: Contact,
        hasLetters: Boolean,
        foldedQuery: String,
        t9Query: String,
        numberQuery: String,
    ): ContactMatch? {
        var bestScore = Int.MAX_VALUE
        var bestNumber = contact.numbers.firstOrNull().orEmpty()

        if (!hasLetters && numberQuery.isNotEmpty()) {
            contact.numbers.forEach { number ->
                val numberKey = digitsKey(number)
                if (numberKey.isEmpty()) return@forEach
                val score = when {
                    numberKey.startsWith(numberQuery) -> SCORE_NUMBER_PREFIX
                    numberQuery.length >= 3 && numberKey.contains(numberQuery) -> SCORE_NUMBER_SUBSTRING
                    else -> Int.MAX_VALUE
                }
                if (score < bestScore) {
                    bestScore = score
                    bestNumber = number
                }
            }
        }

        val nameScore = nameScore(contact.name, hasLetters, foldedQuery, t9Query)
        if (nameScore < bestScore) bestScore = nameScore

        return if (bestScore == Int.MAX_VALUE) null else ContactMatch(contact, bestNumber, bestScore)
    }

    private fun nameScore(
        name: String,
        hasLetters: Boolean,
        foldedQuery: String,
        t9Query: String,
    ): Int {
        val words = fold(name).split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return Int.MAX_VALUE
        val query = if (hasLetters) foldedQuery else t9Query
        if (query.isEmpty()) return Int.MAX_VALUE

        // Name prefix: the whole name (or the T9 digits of it) starts with the query.
        val nameText = if (hasLetters) words.joinToString(" ") else t9Digits(words.joinToString(" "))
        if (nameText.startsWith(query)) return SCORE_NAME_PREFIX

        // Word prefix: any word starts with the query.
        if (words.any { word -> (if (hasLetters) word else t9Digits(word)).startsWith(query) }) {
            return SCORE_WORD_PREFIX
        }

        // Initials, e.g. "jd" for "John Doe" (T9 digits for digit queries).
        val initials = words.mapNotNull { it.firstOrNull() }.joinToString("")
        val initialsText = if (hasLetters) initials else t9Digits(initials)
        if (initialsText.startsWith(query)) return SCORE_INITIALS

        // Anything matching only mid-word is intentionally dropped.
        return Int.MAX_VALUE
    }

    /** Accent-stripped lowercase form used for every comparison. */
    private fun fold(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .lowercase(Locale.ROOT)

    /** Letters mapped to their dialpad digits; digits are kept, other characters dropped. */
    private fun t9Digits(text: String): String = buildString {
        for (ch in text) {
            val mapped = T9Map[ch]
            when {
                mapped != null -> append(mapped)
                ch.isDigit() -> append(ch)
            }
        }
    }

    /** Digits only, ignoring a +91 country code or leading trunk zeros. */
    private fun digitsKey(raw: String): String {
        var digits = raw.filter { it.isDigit() }
        if (digits.length > 10 && digits.startsWith("91")) digits = digits.substring(2)
        return digits.trimStart('0')
    }
}
