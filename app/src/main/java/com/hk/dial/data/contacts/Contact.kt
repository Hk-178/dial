package com.hk.dial.data.contacts

data class Contact(
    val id: Long,
    val lookupKey: String?,
    val name: String,
    val numbers: List<String>,
    val photoUri: String?,
    val starred: Boolean,
) {
    val primaryNumber: String get() = numbers.firstOrNull().orEmpty()
}
