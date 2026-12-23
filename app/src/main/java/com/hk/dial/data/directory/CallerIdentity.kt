package com.hk.dial.data.directory

import com.hk.dial.data.calllog.CallLogEntry

/** Name, photo and number to show for a call or contact row. */
data class CallerIdentity(
    val name: String?,
    val photoUri: String?,
    val number: String,
    val contactId: Long? = null,
)

/**
 * Single place that decides what to show for a number: the live contact first,
 * then the cached call-log identity, then the number itself.
 */
fun NumberDirectorySnapshot.identityFor(
    number: String?,
    countryIso: String = defaultCountryIso,
    fallbackName: String? = null,
    fallbackPhotoUri: String? = null,
): CallerIdentity {
    val clean = number.orEmpty()
    val contact = contactFor(clean, countryIso)
    val latest = latestEntryFor(clean, countryIso)
    return CallerIdentity(
        name = contact?.name?.takeIf { it.isNotBlank() }
            ?: fallbackName?.takeIf { it.isNotBlank() }
            ?: latest?.name?.takeIf { it.isNotBlank() },
        photoUri = contact?.photoUri
            ?: fallbackPhotoUri?.takeIf { it.isNotBlank() }
            ?: latest?.photoUri,
        number = clean,
        contactId = contact?.id,
    )
}

fun NumberDirectorySnapshot.latestEntryFor(
    number: String?,
    countryIso: String = defaultCountryIso,
): CallLogEntry? {
    if (number.isNullOrBlank()) return null
    return entriesFor(listOf(number), countryIso).firstOrNull()
}
