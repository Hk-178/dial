package com.hk.dial.util

import android.telephony.PhoneNumberUtils
import java.util.Locale

fun normalizePhoneNumber(number: String?): String {
    if (number.isNullOrBlank()) return ""
    val normalized = PhoneNumberUtils.normalizeNumber(number) ?: number.filter { it.isDigit() || it == '+' }
    return normalized.ifBlank { number.trim() }
}

fun samePhoneNumber(a: String, b: String): Boolean {
    if (a.isBlank() || b.isBlank()) return false
    if (a == b) return true
    return PhoneNumberUtils.compare(a, b)
}

fun displayNumber(number: String): String = number.trim().ifBlank { "Unknown number" }
