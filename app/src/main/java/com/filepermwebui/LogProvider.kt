package com.lcpatch

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant

internal fun appendLogLine(file: File, line: String) {
    RandomAccessFile(file, "rw").use { output ->
        val end = output.length()
        if (end > 0) {
            output.seek(end - 1)
            // An interrupted append must not swallow the next complete event.
            if (output.read() != '\n'.code) output.write('\n'.code)
        }
        output.write((line + "\n").toByteArray(Charsets.UTF_8))
    }
}

internal fun readLogEvents(file: File): List<JSONObject> {
    if (!file.isFile) return emptyList()
    return file.useLines { lines ->
        lines.mapNotNull { line ->
            try { JSONObject(line) } catch (_: JSONException) { null }
        }.toList()
    }
}

class LogProvider : ContentProvider() {
    companion object {
        const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.logs"
        const val GAME = "com.ProjectMoon.LimbusCompany"
        private const val MAX_ENTRIES = 500
        private const val TRIM_EVERY_APPENDS = 32
        private const val TRIM_SIZE_BYTES = 512 * 1024L
    }

    private val lock = Any()
    private val store: File get() = File(requireNotNull(context).filesDir, "events.jsonl")
    private var appendsSinceTrim = 0

    override fun onCreate() = true

    private fun authorized(): Boolean {
        val context = context ?: return false
        val uid = Binder.getCallingUid()
        if (uid == context.applicationInfo.uid) return true
        return context.packageManager.getPackagesForUid(uid)?.contains(GAME) == true
    }

    private fun trimIfNeeded() {
        if (!store.isFile) return
        if (appendsSinceTrim < TRIM_EVERY_APPENDS && store.length() < TRIM_SIZE_BYTES) return
        val events = readLogEvents(store)
        if (events.size > MAX_ENTRIES) {
            val next = File(store.parentFile, "events.jsonl.next")
            next.bufferedWriter().use { writer ->
                events.takeLast(MAX_ENTRIES).forEach { writer.appendLine(it.toString()) }
            }
            Files.move(next.toPath(), store.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        }
        appendsSinceTrim = 0
    }

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (!authorized()) throw SecurityException("caller is not LCPatch or Limbus Company")
        return synchronized(lock) {
            when (method) {
                "append" -> {
                    val now = System.currentTimeMillis()
                    val timestamp = extras?.getLong("timeMillis", now)?.takeIf { it > 0 && it <= now + 60_000 } ?: now
                    val event = JSONObject()
                        .put("time", Instant.ofEpochMilli(timestamp).toString())
                        .put("level", extras?.getString("level") ?: "INFO")
                        .put("code", extras?.getString("code") ?: "event")
                        .put("message", extras?.getString("message") ?: "")
                        .put("process", extras?.getString("process") ?: "")
                    store.parentFile?.mkdirs()
                    appendLogLine(store, event.toString())
                    appendsSinceTrim++
                    trimIfNeeded()
                    context?.contentResolver?.notifyChange(Uri.parse("content://$AUTHORITY"), null)
                    Bundle().apply { putBoolean("ok", true) }
                }
                "read" -> Bundle().apply {
                    putString("events", JSONArray(readLogEvents(store).takeLast(MAX_ENTRIES)).toString())
                }
                "clear" -> Bundle().apply {
                    if (store.exists()) store.writeText("")
                    appendsSinceTrim = 0
                    context?.contentResolver?.notifyChange(Uri.parse("content://$AUTHORITY"), null)
                    putBoolean("ok", true)
                }
                else -> super.call(method, arg, extras) ?: Bundle.EMPTY
            }
        }
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
