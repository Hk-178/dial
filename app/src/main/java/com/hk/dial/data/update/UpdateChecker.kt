package com.hk.dial.data.update

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val tag: String,
    val name: String,
    val notes: String,
    val apkUrl: String?,
    val htmlUrl: String,
)

object UpdateChecker {
    private const val LATEST_URL = "https://api.github.com/repos/Hk-178/dial/releases/latest"
    private const val PREFS = "dial_settings"
    private const val KEY_AUTO_CHECK = "auto_check_updates"

    fun autoCheckEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_AUTO_CHECK, true)

    fun setAutoCheck(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_AUTO_CHECK, enabled).apply()
    }

    fun currentVersionName(context: Context): String =
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.1.0"
        }.getOrDefault("0.1.0")

    suspend fun fetchLatest(): ReleaseInfo = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "Dial-UpdateChecker")
            connectTimeout = 15000
            readTimeout = 15000
        }
        conn.inputStream.bufferedReader().use { reader ->
            val json = JSONObject(reader.readText())
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    if (name.endsWith(".apk")) {
                        apkUrl = a.optString("browser_download_url").takeIf { it.isNotBlank() }
                        break
                    }
                }
            }
            ReleaseInfo(
                tag = json.optString("tag_name"),
                name = json.optString("name").ifBlank { json.optString("tag_name") },
                notes = json.optString("body").ifBlank { "No release notes." },
                apkUrl = apkUrl,
                htmlUrl = json.optString("html_url", "https://github.com/Hk-178/dial/releases"),
            )
        }
    }

    fun isNewer(latestTag: String, current: String): Boolean {
        fun parse(v: String): List<Int> =
            v.trim().removePrefix("v").removePrefix("V").split('.', '-', '_')
                .mapNotNull { it.toIntOrNull() }
        val l = parse(latestTag)
        val c = parse(current)
        val size = maxOf(l.size, c.size)
        for (i in 0 until size) {
            val li = l.getOrElse(i) { 0 }
            val ci = c.getOrElse(i) { 0 }
            if (li != ci) return li > ci
        }
        return false
    }

    /** Downloads APK to the Downloads folder and returns the local file. */
    suspend fun downloadApk(
        context: Context,
        url: String,
        fileName: String,
        onProgress: (Float) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val dir = runCatching {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).also { if (!it.exists()) it.mkdirs() }
        }.getOrElse {
            (context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.cacheDir).also { if (!it.exists()) it.mkdirs() }
        }
        val out = File(dir, fileName)
        if (out.exists()) out.delete()
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("User-Agent", "Dial-UpdateChecker")
            instanceFollowRedirects = true
            connectTimeout = 20000
            readTimeout = 30000
        }
        val total = conn.contentLengthLong.takeIf { it > 0L } ?: -1L
        conn.inputStream.use { input ->
            out.outputStream().use { output ->
                val buf = ByteArray(16 * 1024)
                var readTotal = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    output.write(buf, 0, n)
                    readTotal += n
                    if (total > 0L) onProgress((readTotal.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
                output.flush()
            }
        }
        if (total <= 0L) onProgress(1f)
        out
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun unknownSourcesIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
            data = android.net.Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
