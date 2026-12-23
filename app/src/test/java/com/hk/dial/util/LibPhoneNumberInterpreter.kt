package com.hk.dial.util

import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat

/**
 * Test double for PhoneNumberUtils backed by the same libphonenumber engine,
 * so number matching can be exercised on the JVM without Android.
 */
object LibPhoneNumberInterpreter : NumberInterpreter {
    private val util = PhoneNumberUtil.getInstance()

    override fun toE164(number: String, countryIso: String): String? = runCatching {
        val parsed = util.parse(number, countryIso.uppercase())
        if (!util.isValidNumber(parsed)) return@runCatching null
        util.format(parsed, PhoneNumberFormat.E164)
    }.getOrNull()

    override fun toNational(number: String, countryIso: String): String? = runCatching {
        val parsed = util.parse(number, countryIso.uppercase())
        if (!util.isValidNumber(parsed)) return@runCatching null
        util.format(parsed, PhoneNumberFormat.NATIONAL)
    }.getOrNull()

    override fun areSame(first: String, second: String, countryIso: String): Boolean = runCatching {
        util.isNumberMatch(first, second) != PhoneNumberUtil.MatchType.NO_MATCH
    }.getOrDefault(first == second)
}
