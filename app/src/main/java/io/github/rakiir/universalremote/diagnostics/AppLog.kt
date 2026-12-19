package io.github.rakiir.universalremote.diagnostics

import android.util.Log
import io.github.rakiir.universalremote.BuildConfig
import io.github.rakiir.universalremote.core.log.Redactor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Local-only diagnostics. Entries are redacted, kept in memory (never in a
 * file, never sent anywhere) and can be exported by the user from Settings.
 * Logcat output is limited to debug builds.
 */
object AppLog {
    private const val TAG = "UniversalRemote"
    private const val MAX_ENTRIES = 500
    private val entries = ArrayDeque<String>()
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun i(message: String) = add("I", message)
    fun w(message: String, error: Throwable? = null) =
        add("W", message + (error?.let { " (${it.javaClass.simpleName})" } ?: ""))

    @Synchronized
    private fun add(level: String, message: String) {
        val clean = Redactor.redact(message)
        entries.addLast("${format.format(Date())} $level $clean")
        while (entries.size > MAX_ENTRIES) entries.removeFirst()
        if (BuildConfig.DEBUG) Log.println(if (level == "W") Log.WARN else Log.INFO, TAG, clean)
    }

    @Synchronized
    fun snapshot(): String = entries.joinToString("\n")
}
