/*  Copyright (C) 2026 OffGrid Courses contributors

    This file is part of OffGrid Courses.

    OffGrid Courses is free software: you can redistribute it and/or modify
    it under the terms of the GNU Affero General Public License as published
    by the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    OffGrid Courses is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU Affero General Public License for more details.

    You should have received a copy of the GNU Affero General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>. */
package io.github.nuthand.offgridcourses.log

import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import io.github.nuthand.offgridcourses.protocol.PLog
import java.io.File
import java.time.format.DateTimeFormatter
import java.time.LocalDateTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * The log: what the app did, kept on the phone for this session and the one before, so a failure
 * in the field can be shared and looked into later. Short events by default; with Debug log on,
 * every Bluetooth message as well. Nothing leaves the phone unless you share it.
 */
object TransferLog {
    /** Above this, Bluetooth messages are no longer written, so a long session cannot fill the phone. */
    private const val MAX_FILE_BYTES = 4_000_000L
    private const val ANDROID_TAG = "OffGridCourses"
    private const val PREFS = "settings"
    private const val KEY_DEBUG = "debug_log"

    private val writer = Executors.newSingleThreadExecutor()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.ROOT)
    private lateinit var logDir: File
    private lateinit var appContext: Context

    /** Bluetooth messages in the log as well. */
    @Volatile
    var debug = false
        private set

    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        debug = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_DEBUG, false)
        logDir = File(appContext.filesDir, "logs").apply { mkdirs() }
        // A new session: the last one becomes the previous one, the one before that goes.
        writer.execute {
            previousFile().delete()
            currentFile().renameTo(previousFile())
        }
        PLog.setSink { level, tag, message -> log(level, tag, message) }
        i("App", "Started ${versionName()} on Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
    }

    fun d(tag: String, message: String) = log(PLog.Level.DEBUG, tag, message)
    fun i(tag: String, message: String) = log(PLog.Level.INFO, tag, message)
    fun w(tag: String, message: String) = log(PLog.Level.WARN, tag, message)
    fun e(tag: String, message: String) = log(PLog.Level.ERROR, tag, message)

    fun setDebug(on: Boolean) {
        debug = on
        appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DEBUG, on).apply()
        i("App", "Debug log ${if (on) "on" else "off"}")
    }

    fun log(level: PLog.Level, tag: String, message: String) {
        // Bluetooth messages and other detail only when asked for.
        if (level == PLog.Level.DEBUG && !debug) return
        val line = synchronized(timeFormat) { timeFormat.format(Date()) } + " " + level.name[0] + " " + tag + ": " + message
        when (level) {
            PLog.Level.DEBUG -> Log.d(ANDROID_TAG, "$tag: $message")
            PLog.Level.INFO -> Log.i(ANDROID_TAG, "$tag: $message")
            PLog.Level.WARN -> Log.w(ANDROID_TAG, "$tag: $message")
            PLog.Level.ERROR -> Log.e(ANDROID_TAG, "$tag: $message")
        }
        if (::logDir.isInitialized) {
            writer.execute { append(level, line) }
        }
    }

    private fun currentFile() = File(logDir, "offgrid.log")
    private fun previousFile() = File(logDir, "offgrid.1.log")

    private fun append(level: PLog.Level, line: String) {
        try {
            val file = currentFile()
            if (level == PLog.Level.DEBUG && file.length() > MAX_FILE_BYTES) return
            file.appendText(line + "\n")
        } catch (e: Exception) {
            Log.e(ANDROID_TAG, "Could not write log", e)
        }
    }

    /** Builds a share intent for the log, as one text file, after pending lines are written. */
    fun shareIntent(context: Context): Intent {
        // Date and time in the name, so several shared logs are told apart:
        // offgridcourses-log-2026-12-13_2208.txt
        val stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm", Locale.ROOT))
        val shared = writer.submit<File> {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            // Earlier copies are no longer needed once shared; the open route file, for map apps, stays.
            dir.listFiles()?.filter { it.name.endsWith(".txt") }?.forEach { it.delete() }
            val out = File(dir, "offgridcourses-log-$stamp.txt")
            out.writeText(
                "OffGrid Courses ${versionName()}\n" +
                    "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}\n\n"
            )
            if (previousFile().exists()) {
                out.appendText("--- Previous session\n" + previousFile().readText() + "\n")
            }
            out.appendText("--- This session\n")
            if (currentFile().exists()) out.appendText(currentFile().readText())
            out
        }.get()
        val uri = FileProvider.getUriForFile(context, context.packageName + ".logs", shared)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "OffGrid Courses log $stamp")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, null)
    }

    @Suppress("DEPRECATION")
    private fun versionName(): String = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }
}
