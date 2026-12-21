package com.hk.dial.data.contacts

import android.content.Context
import java.io.File

/** Per-contact call-screen wallpaper, stored as an app-private JPEG. */
object CallWallpaperStore {
    private fun file(context: Context, contactId: Long): File =
        File(File(context.filesDir, "call_wallpapers"), "$contactId.jpg")

    fun has(context: Context, contactId: Long): Boolean = file(context, contactId).exists()

    fun save(context: Context, contactId: Long, bytes: ByteArray): Boolean = runCatching {
        file(context, contactId).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        true
    }.getOrDefault(false)

    fun read(context: Context, contactId: Long): ByteArray? = runCatching {
        file(context, contactId).takeIf { it.exists() }?.readBytes()
    }.getOrNull()

    fun remove(context: Context, contactId: Long) {
        runCatching { file(context, contactId).delete() }
    }
}
