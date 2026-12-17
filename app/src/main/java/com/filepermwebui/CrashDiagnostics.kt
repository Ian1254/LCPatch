package com.lcpatch

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.AtomicFile
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

object CrashDiagnostics {
    private var lastCaptureElapsedRealtime: Long? = null
    private var lastCaptureMode: PatchMode? = null
    private const val MIN_CAPTURE_INTERVAL_MS = 60_000L

    @Synchronized
    @JvmOverloads
    fun capture(context: Context, force: Boolean = false) {
        val mode = TranslationRepository(context).patchMode()
        if (mode == PatchMode.CONTAINER && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try { importContainerExits(context) }
            catch (error: Exception) { Log.w("LCPatchContainer", "Unable to read process exit history", error) }
        }
        val now = SystemClock.elapsedRealtime()
        val last = lastCaptureElapsedRealtime
        if (!force && lastCaptureMode == mode && last != null && now - last in 0 until MIN_CAPTURE_INTERVAL_MS) return
        val sections = GameDiagnosticCollector { request ->
            RootShell.run(request.command, timeoutMs = 6_000L, maxOutputChars = request.maxChars, keepTail = request.keepTail)
        }.collect(mode, ContainerFiles(context.filesDir).log)
        val previous = readSections(context, "game-diagnostics.json")
        val history = readSections(context, "game-diagnostics-history.json").associateBy { it.source }.toMutableMap()
        previous.filter { it.text.isNotBlank() && it.status in setOf(DiagnosticStatus.COLLECTED, DiagnosticStatus.TRUNCATED) }
            .forEach { history[it.source] = it }
        writeSections(context, "game-diagnostics-history.json", history.values.toList())
        writeSections(context, "game-diagnostics.json", sections)
        sections.firstOrNull { it.source == "原生模組事件" && it.text.isNotBlank() }?.let { importNative(context, mode, it.text) }
        val digest = MessageDigest.getInstance("SHA-256").digest(sections.joinToString { "${it.source}|${it.status}|${it.text}|${it.detail}" }.toByteArray())
            .joinToString("") { "%02x".format(it) }
        val prefs = context.getSharedPreferences("diagnostics", Context.MODE_PRIVATE)
        if (prefs.getString("last_capture_hash", null) != digest) {
            LogRepository.append(context, "INFO", "diagnostics.capture", sections.joinToString("；") { "${it.source}：${it.status.label}" })
            prefs.edit().putString("last_capture_hash", digest).apply()
        }
        lastCaptureMode = mode
        lastCaptureElapsedRealtime = SystemClock.elapsedRealtime()
    }

    @Synchronized
    internal fun latest(context: Context): List<DiagnosticSection> {
        val current = readSections(context, "game-diagnostics.json")
        val history = readSections(context, "game-diagnostics-history.json").filter { old ->
            current.none { it.source == old.source && it.text.isNotBlank() }
        }.map { it.copy(source = "${it.source}（上次可用快照）", detail = "歷史資料，不是本次收集結果。${it.detail}") }
        return current + history
    }

    @Synchronized
    fun clear(context: Context, clearEvents: () -> Unit) {
        if (TranslationRepository(context).patchMode() == PatchMode.CONTAINER) {
            val log = ContainerFiles(context.filesDir).log
            if (log.exists()) log.outputStream().use { it.fd.sync() }
        }
        val nativeResult = if (TranslationRepository(context).rootMode()) {
            RootShell.run("if [ -f '${GameDiagnosticCollector.NATIVE_LOG}' ]; then truncate -s 0 '${GameDiagnosticCollector.NATIVE_LOG}'; fi", timeoutMs = 6_000L)
        } else null
        listOf("game-diagnostics.json", "game-diagnostics-history.json").forEach {
            AtomicFile(File(context.filesDir, it)).delete()
        }
        lastCaptureElapsedRealtime = null
        context.getSharedPreferences("diagnostics", Context.MODE_PRIVATE).edit()
            .remove("last_capture_hash").remove("container_exit_keys")
            .putLong("container_exits_cleared_at", System.currentTimeMillis()).apply()
        clearEvents()
        if (nativeResult != null && !nativeResult.success) {
            LogRepository.append(context, "WARN", "diagnostics.clear_partial", "App 記錄已清除，原生檔案未能清除：${nativeResult.output.take(1000)}")
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.R)
    private fun importContainerExits(context: Context) {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return
        val prefs = context.getSharedPreferences("diagnostics", Context.MODE_PRIVATE)
        val seen = prefs.getStringSet("container_exit_keys", emptySet()).orEmpty()
        val clearedAt = prefs.getLong("container_exits_cleared_at", 0L)
        val process = Regex("${Regex.escape(context.packageName)}:(?:p[0-9]+|x)")
        val current = mutableSetOf<String>()
        val exits = manager.getHistoricalProcessExitReasons(context.packageName, 0, 32)
        for (exit in exits.asReversed()) {
            if (exit.timestamp <= clearedAt || !process.matches(exit.processName)) continue
            val key = "${exit.timestamp}:${exit.pid}"
            if (!current.add(key) || key in seen) continue
            val (level, reason) = when (exit.reason) {
                ApplicationExitInfo.REASON_CRASH -> "ERROR" to "Java 異常"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "ERROR" to "原生程式崩潰"
                ApplicationExitInfo.REASON_ANR -> "ERROR" to "程序無回應"
                ApplicationExitInfo.REASON_LOW_MEMORY -> "WARN" to "系統記憶體不足"
                ApplicationExitInfo.REASON_SIGNALED -> "INFO" to "收到退出訊號"
                else -> "INFO" to "程序退出"
            }
            LogRepository.append(context, level, "container.process.exit",
                "$reason（pid=${exit.pid}，reason=${exit.reason}，status=${exit.status}）",
                exit.processName, exit.timestamp)
            prefs.edit().putStringSet("container_exit_keys", seen + current).apply()
        }
        if (current != seen) prefs.edit().putStringSet("container_exit_keys", current).apply()
    }

    private fun importNative(context: Context, mode: PatchMode, raw: String) {
        val prefs = context.getSharedPreferences("diagnostics", Context.MODE_PRIVATE)
        val prefix = if (mode == PatchMode.CONTAINER) "container_last_native" else "last_native"
        val previous = prefs.getLong("${prefix}_time", 0L)
        val previousKeys = prefs.getStringSet("${prefix}_keys", emptySet()).orEmpty()
        val batch = newNativeBreadcrumbs(raw, previous, previousKeys)
        batch.events.forEach { row -> LogRepository.append(context, row.level, row.code, row.message, GameDiagnosticParser.GAME, row.time) }
        prefs.edit().putLong("${prefix}_time", batch.latestTime).putStringSet("${prefix}_keys", batch.latestKeys).apply()
    }

    private fun readSections(context: Context, name: String): List<DiagnosticSection> = try {
        val file = AtomicFile(File(context.filesDir, name))
        val array = JSONArray(file.openRead().bufferedReader().use { it.readText() })
        (0 until array.length()).map { index ->
            val row = array.getJSONObject(index)
            DiagnosticSection(row.getString("source"), DiagnosticStatus.valueOf(row.getString("status")),
                row.getString("time"), row.optString("detail"), row.optString("text"))
        }
    } catch (_: Exception) { emptyList() }

    private fun writeSections(context: Context, name: String, sections: List<DiagnosticSection>) {
        val array = JSONArray()
        sections.forEach { row -> array.put(JSONObject().put("source", row.source).put("status", row.status.name)
            .put("time", row.time).put("detail", row.detail).put("text", row.text)) }
        val file = AtomicFile(File(context.filesDir, name))
        val stream = file.startWrite()
        try { stream.write(array.toString().toByteArray()); file.finishWrite(stream) }
        catch (error: Exception) { file.failWrite(stream); throw error }
    }
}
