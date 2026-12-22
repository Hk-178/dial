package com.hk.dial.ui.keypad

import com.hk.dial.data.contacts.Contact
import com.hk.dial.util.normalizePhoneNumber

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

data class T9Match(
    val contact: Contact,
    val number: String,
    val score: Int,
)

class T9Index(contacts: List<Contact>) {
    private data class Entry(
        val contact: Contact,
        val number: String,
        val normalizedDigits: String,
        val nameDigits: String,
        val nameTokens: List<String>,
    )

    private val entries: List<Entry> = contacts.flatMap { contact ->
        contact.numbers.map { number ->
            Entry(
                contact = contact,
                number = number,
                normalizedDigits = normalizePhoneNumber(number).filter { it.isDigit() },
                nameDigits = nameToDigits(contact.name),
                nameTokens = contact.name.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() },
            )
        }
    }

    fun search(query: String, limit: Int = 20): List<T9Match> {
        val digits = query.filter { it.isDigit() }
        if (digits.isBlank()) return emptyList()
        val out = ArrayList<T9Match>(limit)
        for (entry in entries) {
            val score = score(entry, digits) ?: continue
            out += T9Match(entry.contact, entry.number, score)
            if (out.size >= 120) break
        }
        return out
            .sortedWith(compareBy<T9Match> { it.score }.thenBy { it.contact.name.lowercase() })
            .distinctBy { it.contact.id to it.number }
            .take(limit)
    }

    private fun score(entry: Entry, digits: String): Int? {
        val numberIndex = entry.normalizedDigits.indexOf(digits)
        val nameIndex = nameMatchIndex(entry, digits) // 0 = best/start

        return when {
            // Dialpad number priority: match by number order/position first.
            numberIndex == 0 -> 0
            numberIndex == 1 -> 1
            numberIndex > 1 -> 2 + numberIndex.coerceAtMost(50)
            // Alphabet/T9 name logic after number-position matches.
            nameIndex == 0 -> 100
            nameIndex != null -> 110 + nameIndex.coerceAtMost(50)
            else -> null
        }
    }

    /**
     * Name matching uses alphabet/T9 logic.
     * Returns best match index: 0 means starts at beginning (prefix/initials), higher means later.
     */
    private fun nameMatchIndex(entry: Entry, digits: String): Int? {
        if (digits.isBlank()) return null
        val tokenInitials = entry.nameTokens.joinToString("") { token ->
            token.firstOrNull()?.let { T9Map[it] }.orEmpty()
        }
        val tokenDigits = entry.nameTokens.map { token -> nameToDigits(token) }

        val candidates = ArrayList<Int>(8)

        if (tokenInitials.startsWith(digits)) candidates += 0
        tokenDigits.forEachIndexed { tokenIndex, td ->
            if (td.startsWith(digits)) candidates += tokenIndex // earlier token = better
        }
        if (entry.nameDigits.startsWith(digits)) candidates += 0

        val compactIndex = entry.nameDigits.indexOf(digits)
        if (compactIndex >= 0) candidates += compactIndex
        val initialsIndex = tokenInitials.indexOf(digits)
        if (initialsIndex >= 0) candidates += initialsIndex
        for (td in tokenDigits) {
            val idx = td.indexOf(digits)
            if (idx >= 0) candidates += idx
        }

        return candidates.minOrNull()
    }
}

private fun nameToDigits(name: String): String = buildString {
    for (ch in name.lowercase()) {
        val mapped = T9Map[ch]
        if (mapped != null) append(mapped)
    }
}
