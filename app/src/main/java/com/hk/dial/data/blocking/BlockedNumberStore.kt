package com.hk.dial.data.blocking

import android.content.Context
import com.hk.dial.util.phoneCountryIso
import com.hk.dial.util.phoneMatchKey

/**
 * Numbers Dial rejects on arrival. Entries are stored as entered and matched by
 * their normalised key (plus the last 10 digits), so formatting differences and
 * numbers saved with or without a country code still match.
 */
object BlockedNumberStore {
    private const val PREFS = "dial_blocked"
    private const val KEY = "numbers"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun blockedNumbers(context: Context): List<String> =
        prefs(context).getStringSet(KEY, emptySet()).orEmpty().sorted()

    fun isBlocked(context: Context, number: String): Boolean {
        if (number.isBlank()) return false
        val country = phoneCountryIso(context)
        val keys = matchKeys(number, country)
        if (keys.isEmpty()) return false
        return blockedNumbers(context).any { entry ->
            matchKeys(entry, country).any(keys::contains)
        }
    }

    /** Adds [number] to the block list; returns false if it was already blocked. */
    fun block(context: Context, number: String): Boolean {
        val clean = number.trim()
        if (clean.isBlank() || isBlocked(context, clean)) return false
        val updated = blockedNumbers(context).toMutableSet().apply { add(clean) }
        return prefs(context).edit().putStringSet(KEY, updated).commit()
    }

    fun unblock(context: Context, number: String) {
        val country = phoneCountryIso(context)
        val keys = matchKeys(number, country)
        val remaining = blockedNumbers(context)
            .filterNot { entry -> matchKeys(entry, country).any(keys::contains) }
            .toSet()
        prefs(context).edit().putStringSet(KEY, remaining).apply()
    }

    private fun matchKeys(number: String, country: String): Set<String> {
        val digits = number.filter(Char::isDigit)
        return buildSet {
            phoneMatchKey(number, country).takeIf { it.isNotEmpty() }?.let(::add)
            if (digits.length >= 7) add(digits.takeLast(10))
        }
    }
}
