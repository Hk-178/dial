package com.hk.dial.data.recordings

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore

data class Recording(
    val uri: Uri,
    val title: String,
    val dateMillis: Long,
    val sizeBytes: Long,
    val durationMillis: Long,
)

/** App-owned call recordings, written to the shared Recordings folder via MediaStore. */
object CallRecordingStore {
    private val RELATIVE_PATH = "${Environment.DIRECTORY_RECORDINGS}/Dial"

    fun storagePermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    fun hasStoragePermission(context: Context): Boolean = storagePermissions().all {
        context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED
    }

    fun hasMicrophonePermission(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    /** Creates a pending MediaStore row and returns the URI to write the audio into. */
    fun createPending(context: Context, label: String): Uri? = runCatching {
        val stamp = System.currentTimeMillis()
        val safeLabel = label.takeIf { it.isNotBlank() } ?: "Unknown"
        val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(stamp))
        val time = java.text.SimpleDateFormat("HH-mm-ss", java.util.Locale.US).format(java.util.Date(stamp))
        val timeDisplay = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date(stamp))
        val name = "$safeLabel : $date : $timeDisplay"
        val safeFileLabel = Regex("""[\\/:*?"<>|]""").replace(safeLabel, "_").trim()
        val fileName = "$safeFileLabel _ ${date} _ $time"
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.TITLE, name)
            put(MediaStore.Audio.Media.DISPLAY_NAME, "$fileName.m4a")
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH, RELATIVE_PATH)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            put(MediaStore.Audio.Media.DATE_ADDED, stamp / 1000)
        }
        context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
    }.getOrNull()

    /** Opens the writable descriptor for a pending recording. */
    fun openForWrite(context: Context, uri: Uri): ParcelFileDescriptor? =
        runCatching { context.contentResolver.openFileDescriptor(uri, "w") }.getOrNull()

    /** Publishes a finished recording so media players (and this app) can see it. */
    fun finalize(context: Context, uri: Uri, durationMillis: Long) {
        val size = runCatching {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: 0L
        }.getOrDefault(0L)
        runCatching {
            context.contentResolver.update(
                uri,
                ContentValues().apply {
                    put(MediaStore.MediaColumns.SIZE, size)
                    put(MediaStore.Audio.Media.DURATION, durationMillis)
                    put(MediaStore.MediaColumns.IS_PENDING, 0)
                },
                null,
                null,
            )
        }
    }

    fun discard(context: Context, uri: Uri?) {
        if (uri == null) return
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    fun delete(context: Context, uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    /** Recordings created by this app, newest first. Requires storage permission. */
    fun list(context: Context): List<Recording> {
        if (!hasStoragePermission(context)) return emptyList()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.MediaColumns.IS_PENDING}=0 AND " +
            "${MediaStore.MediaColumns.OWNER_PACKAGE_NAME}=?"
        val cursor = runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                arrayOf(context.packageName),
                "${MediaStore.Audio.Media.DATE_ADDED} DESC",
            )
        }.getOrNull() ?: return emptyList()
        return cursor.use { c ->
            val idColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
            val dateColumn = c.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
            val sizeColumn = c.getColumnIndex(MediaStore.Audio.Media.SIZE)
            val durationColumn = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(idColumn)
                    add(
                        Recording(
                            uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
                            title = if (titleColumn >= 0) c.getString(titleColumn).orEmpty() else "Call recording",
                            dateMillis = if (dateColumn >= 0) c.getLong(dateColumn) * 1000L else 0L,
                            sizeBytes = if (sizeColumn >= 0) c.getLong(sizeColumn) else 0L,
                            durationMillis = if (durationColumn >= 0) c.getLong(durationColumn) else 0L,
                        )
                    )
                }
            }
        }
    }
}
