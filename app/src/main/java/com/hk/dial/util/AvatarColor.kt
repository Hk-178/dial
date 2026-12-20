package com.hk.dial.util

import androidx.compose.ui.graphics.Color
import kotlin.math.absoluteValue

private val AvatarColors = listOf(
    Color(0xFF5B8DEF),
    Color(0xFF7A6BEF),
    Color(0xFF4CAF93),
    Color(0xFFE08A5B),
    Color(0xFF4FA3D1),
    Color(0xFFB07CC6),
    Color(0xFF6B9E5A),
    Color(0xFFD06B8A),
)

fun avatarColorFor(key: String): Color {
    if (key.isBlank()) return Color(0xFF5A5A5E)
    return AvatarColors[key.hashCode().absoluteValue % AvatarColors.size]
}

fun avatarLetter(name: String?, number: String): String {
    val source = name?.trim()?.takeIf { it.isNotEmpty() } ?: number.trim()
    val letter = source.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
    return letter?.toString() ?: "#"
}
