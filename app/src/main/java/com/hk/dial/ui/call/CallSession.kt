package com.hk.dial.ui.call

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class ActiveCall(
    val name: String,
    val number: String,
    val photoUri: String? = null,
    val contactId: Long? = null,
    val outgoing: Boolean = true,
)

/**
 * In-app call session. The system still owns the real call; this drives our own
 * ongoing-call surface and its controls.
 */
object CallSession {
    var active by mutableStateOf<ActiveCall?>(null)
        private set

    fun begin(
        number: String,
        name: String? = null,
        photoUri: String? = null,
        contactId: Long? = null,
        outgoing: Boolean = true,
    ) {
        val clean = number.trim()
        if (clean.isBlank()) return
        active = ActiveCall(
            name = name?.takeIf { it.isNotBlank() } ?: clean,
            number = clean,
            photoUri = photoUri,
            contactId = contactId,
            outgoing = outgoing,
        )
    }

    fun end() {
        active = null
    }
}
