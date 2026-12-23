package com.hk.dial.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val latestVersion: String,
    val releaseUrl: String,
    val downloadUrl: String?,
    val releaseNotes: String = "",
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val info: UpdateInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Failed(val message: String) : UpdateCheckResult
}

object UpdateChecker {
    private const val PREFS = "dial_settings"
    private const val KEY_AUTO_CHECK = "auto_check_updates"

    fun autoCheckEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_CHECK, true)

    fun setAutoCheck(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }

    fun currentVersionName(context: Context): String {
        return runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "0.0.0" }
    }

    suspend fun checkForUpdates(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val current = currentVersionName(context)
        try {
            val conn = (URL("https://api.github.com/repos/Hk-178/dial/releases/latest").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Dial/$current (Android ${Build.VERSION.RELEASE})")
            }
            try {
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Failed("Could not check for updates")
                }
                val json = JSONObject(body)
                val tag = json.optString("tag_name").removePrefix("v").trim()
                val releaseUrl = json.optString("html_url").ifBlank { "https://github.com/Hk-178/dial/releases/latest" }
                val releaseNotes = json.optString("body").trim()
                val downloadUrl = json.optJSONArray("assets")
                    ?.let { arr ->
                        (0 until arr.length())
                            .map { arr.getJSONObject(it) }
                            .firstOrNull { it.optString("name").endsWith(".apk") }
                            ?.optString("browser_download_url")
                            ?.takeIf { it.isNotBlank() }
                    }
                if (tag.isBlank()) return@withContext UpdateCheckResult.Failed("Could not read latest version")
                if (isNewerVersion(tag, current)) {
                    UpdateCheckResult.UpdateAvailable(UpdateInfo(tag, releaseUrl, downloadUrl, releaseNotes))
                } else {
                    UpdateCheckResult.UpToDate(current)
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            UpdateCheckResult.Failed("No internet connection or GitHub unavailable")
        }
    }

    fun isNewerVersion(latest: String, current: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").split('.', '-', '_')
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = parts(latest)
        val c = parts(current)
        val n = maxOf(l.size, c.size)
        for (i in 0 until n) {
            val lv = l.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (lv != cv) return lv > cv
        }
        return false
    }

    suspend fun downloadUpdateApk(
        context: Context,
        url: String,
        version: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "dial")
        if (!dir.exists()) dir.mkdirs()
        val target = File(dir, "dial-$version.apk")
        val tmp = File(dir, "dial-$version.apk.part")
        if (tmp.exists()) tmp.delete()

        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Dial/${currentVersionName(context)}")
        }
        try {
            conn.connect()
            val code = conn.responseCode
            if (code !in 200..299) error("Download failed ($code)")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(DEFAULT_BUFFER_SIZE)
                    var readTotal = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        readTotal += n
                        if (total > 0) onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                    out.flush()
                }
            }
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            onProgress(1f)
            target
        } finally {
            conn.disconnect()
            if (tmp.exists() && !target.exists()) tmp.delete()
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    fun installApk(context: Context, file: File) {
        // Must match the "shared" cache-path exposed by the FileProvider.
        val shareDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val staged = File(shareDir, file.name)
        file.copyTo(staged, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", staged)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
