package com.hk.dial.data.contacts

import android.content.Context
import java.io.File

/** Per-contact call-screen wallpaper, stored as an app-private JPEG. */
object CallWallpaperStore {
    private fun file(context: Context, contactId: Long): File =
        File(File(context.filesDir, "call_wallpapers"), "$contactId.jpg")
    private fun defaultFile(context: Context): File =
        File(File(context.filesDir, "call_wallpapers"), "default.jpg")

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

    fun hasDefault(context: Context): Boolean = defaultFile(context).exists()

    fun saveDefault(context: Context, bytes: ByteArray): Boolean = runCatching {
        defaultFile(context).apply { parentFile?.mkdirs() }.writeBytes(bytes)
        true
    }.getOrDefault(false)

    fun readDefault(context: Context): ByteArray? = runCatching {
        defaultFile(context).takeIf { it.exists() }?.readBytes()
    }.getOrNull()

    fun removeDefault(context: Context) {
        runCatching { defaultFile(context).delete() }
    }

    /** Contact-specific wallpaper, falling back to default. */
    fun readForContact(context: Context, contactId: Long?): ByteArray? {
        if (contactId != null) read(context, contactId)?.let { return it }
        return readDefault(context)
    }

    private fun syncFile(context: Context, contactId: Long): File =
        File(File(context.filesDir, "call_wallpapers"), "$contactId.synced")

    fun isSynced(context: Context, contactId: Long): Boolean = syncFile(context, contactId).exists()

    fun setSynced(context: Context, contactId: Long, synced: Boolean) {
        runCatching {
            val f = syncFile(context, contactId)
            if (synced) { f.parentFile?.mkdirs(); f.writeText("1") } else f.delete()
        }
    }
}
