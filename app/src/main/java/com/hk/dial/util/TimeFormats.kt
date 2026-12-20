package com.hk.dial.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun formatCallDate(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    val cal = Calendar.getInstance().apply { timeInMillis = timestamp }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    return when {
        sameDay(cal, today) -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        sameYear(cal, today) -> SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(timestamp))
    }
}

private fun sameDay(a: Calendar, b: Calendar): Boolean =
    a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)

private fun sameYear(a: Calendar, b: Calendar): Boolean = a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
