package com.hk.dial.util

import android.content.Context
import android.telecom.PhoneAccountHandle
import android.telephony.PhoneNumberUtils
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import java.util.Locale

fun normalizePhoneNumber(number: String?): String {
    if (number.isNullOrBlank()) return ""
    val normalized = PhoneNumberUtils.normalizeNumber(number) ?: number.filter { it.isDigit() || it == '+' }
    return normalized.ifBlank { number.trim() }
}

/** PhoneNumberUtils-backed interpreter used everywhere on device. */
object PlatformNumberInterpreter : NumberInterpreter {
    override fun toE164(number: String, countryIso: String): String? = runCatching {
        PhoneNumberUtils.formatNumberToE164(number, countryIso.uppercase(Locale.ROOT))
    }.getOrNull()?.takeIf { it.isNotBlank() }

    override fun toNational(number: String, countryIso: String): String? = runCatching {
        PhoneNumberUtils.formatNumber(number, countryIso.uppercase(Locale.ROOT))
    }.getOrNull()?.takeIf { it.isNotBlank() }

    override fun areSame(first: String, second: String, countryIso: String): Boolean = runCatching {
        PhoneNumberUtils.areSamePhoneNumber(first, second, countryIso.lowercase(Locale.ROOT))
    }.getOrDefault(first == second)
}

// Device-facing overloads so call sites don't have to name the interpreter.
fun toE164Number(number: String?, countryIso: String): String? =
    toE164Number(number, countryIso, PlatformNumberInterpreter)

fun phoneMatchKey(number: String?, countryIso: String): String =
    phoneMatchKey(number, countryIso, PlatformNumberInterpreter)

fun sameNumber(a: String?, b: String?, countryIso: String): Boolean =
    sameNumber(a, b, countryIso, PlatformNumberInterpreter)

/**
 * Country used to interpret a number: the SIM that handled the call, then the
 * network country, then the device locale.
 */
fun phoneCountryIso(context: Context, account: PhoneAccountHandle? = null): String {
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    val simFromAccount = account?.let { handle ->
        runCatching {
            val subscriptionId = telephony?.getSubscriptionId(handle)
                ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
            if (subscriptionId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                telephony?.createForSubscriptionId(subscriptionId)?.simCountryIso
            } else {
                null
            }
        }.getOrNull()
    }
    val sim = simFromAccount?.takeIf { it.isNotBlank() }
        ?: runCatching { telephony?.simCountryIso }.getOrNull()?.takeIf { it.isNotBlank() }
    val network = runCatching { telephony?.networkCountryIso }.getOrNull()?.takeIf { it.isNotBlank() }
    val locale = Locale.getDefault().country.takeIf { it.isNotBlank() }
    return (sim ?: network ?: locale).orEmpty().uppercase(Locale.ROOT)
}

/** Every country that may have produced a number on this device (default plus active SIMs). */
fun phoneCountryIsos(context: Context): List<String> {
    val countries = linkedSetOf(phoneCountryIso(context))
    val subscriptions = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
    runCatching {
        subscriptions?.activeSubscriptionInfoList.orEmpty().forEach { info ->
            info.countryIso?.takeIf { it.isNotBlank() }?.let { countries += it.uppercase(Locale.ROOT) }
        }
    }
    val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
    runCatching {
        telephony?.networkCountryIso?.takeIf { it.isNotBlank() }?.let { countries += it.uppercase(Locale.ROOT) }
    }
    return countries.toList()
}

fun displayNumber(number: String): String = number.trim().ifBlank { "Unknown number" }

/** Formats a number for display using the given country; returns it unchanged if it can't. */
fun formatPhoneNumber(number: String, countryIso: String): String {
    if (number.isBlank() || countryIso.isBlank()) return number
    val formatted = runCatching {
        PhoneNumberUtils.formatNumber(number, countryIso.uppercase(Locale.ROOT))
    }.getOrNull()
    return formatted?.takeIf { it.isNotBlank() } ?: number
}
