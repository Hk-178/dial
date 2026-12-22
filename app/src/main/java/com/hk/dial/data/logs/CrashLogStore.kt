package com.hk.dial.data.logs

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLogStore {
    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { save(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun save(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        PrintWriter(sw).use { pw ->
            pw.println("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())}")
            pw.println("Thread: ${thread.name}")
            pw.println()
            throwable.printStackTrace(pw)
        }
        file(context).writeText(sw.toString())
    }

    fun read(context: Context): String {
        val f = file(context)
        return if (f.exists()) f.readText() else ""
    }

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }

    fun readLogcat(maxLines: Int = 400): String {
        return runCatching {
            val process = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", maxLines.toString(), "*:I"))
            val out = process.inputStream.bufferedReader().readText()
            val err = process.errorStream.bufferedReader().readText()
            (out + if (err.isBlank()) "" else "\n$err").trim()
        }.getOrElse { "Could not read logcat: ${it.message}" }
    }

    private fun file(context: Context): File = File(context.filesDir, FILE_NAME)
}
