package com.hk.dial.ui

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.GZIPInputStream

/**
 * Debug-only strict mode: crashes loudly when an allowlisted SF Symbol cannot resolve.
 * The allowlist is packaged only in debug assets (app/src/debug/assets/used-symbols.txt).
 */
object TrimSymbolDebugCheck {
    private const val TAG = "TrimSymbolCheck"

    suspend fun verify(context: Context) {
        val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!debuggable) return
        val names = withContext(Dispatchers.IO) {
            runCatching {
                context.assets.open("used-symbols.txt").bufferedReader().use { it.readLines() }
            }.getOrNull()
        } ?: return
        val allowlist = names.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        if (allowlist.isEmpty()) return

        val nameMap = withContext(Dispatchers.IO) {
            GZIPInputStream(context.assets.open("glasmio/sfcompose/names.sfc")).bufferedReader().use { reader ->
                buildMap {
                    reader.forEachLine { line ->
                        if (line.isEmpty()) return@forEachLine
                        val tab = line.indexOf('\t')
                        if (tab < 0) put(line, line) else put(line.substring(0, tab), line.substring(tab + 1))
                    }
                }
            }
        }
        val missing = allowlist.filter { nameMap[it] == null }
        if (missing.isNotEmpty()) {
            missing.forEach { Log.e(TAG, "MISSING SYMBOL: $it") }
            throw IllegalStateException("Missing SF Symbols (${missing.size}): ${missing.joinToString(", ")}")
        }
        Log.i(TAG, "All ${allowlist.size} allowlisted symbols resolved")
    }
}
