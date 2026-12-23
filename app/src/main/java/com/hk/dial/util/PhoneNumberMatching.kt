package com.hk.dial.util

/**
 * Pluggable phone-number parsing. Production uses [PlatformNumberInterpreter]
 * (backed by PhoneNumberUtils); tests can supply another libphonenumber-backed
 * implementation. This file has no Android dependency so it can be tested on the JVM.
 */
interface NumberInterpreter {
    fun toE164(number: String, countryIso: String): String?
    fun toNational(number: String, countryIso: String): String?
    fun areSame(first: String, second: String, countryIso: String): Boolean
}

/** Digits only, used as the exact-match fallback for short codes and service numbers. */
fun digitsOnlyNumber(number: String?): String = (number ?: "").filter { it.isDigit() }

/** E.164 form of a number, or null when it cannot be interpreted (short codes, service numbers). */
fun toE164Number(
    number: String?,
    countryIso: String,
    interpreter: NumberInterpreter,
): String? {
    if (number.isNullOrBlank() || countryIso.isBlank()) return null
    return interpreter.toE164(number, countryIso)?.takeIf { it.isNotBlank() }
}

/**
 * Index key for a number: its E.164 form when it can be interpreted, otherwise
 * the exact digits (so short codes and service numbers still match themselves).
 */
fun phoneMatchKey(
    number: String?,
    countryIso: String,
    interpreter: NumberInterpreter,
): String {
    return toE164Number(number, countryIso, interpreter) ?: digitsOnlyNumber(number)
}

/** Whether two numbers are the same, using the platform's country-aware comparison. */
fun sameNumber(
    a: String?,
    b: String?,
    countryIso: String,
    interpreter: NumberInterpreter,
): Boolean {
    if (a.isNullOrBlank() || b.isNullOrBlank()) return false
    if (countryIso.isBlank()) return digitsOnlyNumber(a) == digitsOnlyNumber(b)
    val first = toE164Number(a, countryIso, interpreter)
    val second = toE164Number(b, countryIso, interpreter)
    if (first != null && second != null) {
        return interpreter.areSame(first, second, countryIso)
    }
    return digitsOnlyNumber(a) == digitsOnlyNumber(b)
}
