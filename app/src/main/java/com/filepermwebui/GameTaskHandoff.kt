package com.lcpatch

import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private const val PATCH = "com.lcpatch/.MainActivity"
private const val GAME = "com.ProjectMoon.LimbusCompany/.LimbusCompanyActivity"

// Android 9/10 keep window focus in a separate dump. Keep the original manual
// flow there rather than making a decision from two non-atomic snapshots.
internal fun automaticHandoff(language: String, sdk: Int) = language == "jp" && sdk >= 30

internal data class LiveTask(val id: Int, val record: String, val pid: Int)
internal data class TaskSnapshot(val patch: LiveTask?, val game: LiveTask?, val focused: LiveTask?, val paused: LiveTask?)

private val activity = Regex("""ActivityRecord\{(\w+) u(\d+) (\S+) t(\d+)\}""")
private val history = Regex("""\* Hist\s+#\d+: (.*)""")
private val process = Regex("""app=ProcessRecord\{\w+ (\d+):([^/]+)/[^}]+\}""")
private val window = Regex("""mCurrentFocus=Window\{\w+ u(\d+) (\S+)\}""")

private fun shortName(component: String) = component.replace("/" + component.substringBefore('/') + ".", "/.")

/** Require a live process attached to the top activity of each task, not just a
 * matching package somewhere in Recents or one of several pidof results. */
internal fun taskSnapshot(dump: String, user: Int): TaskSnapshot {
    val tasks = mutableMapOf<String, MutableList<LiveTask>>()
    val visited = mutableSetOf<Int>()
    val lifecycle = mutableMapOf<LiveTask, String>()
    var candidate: MatchResult? = null
    var live: LiveTask? = null
    var focused: MatchResult? = null
    var focusWindow: MatchResult? = null
    var focusedApps = 0
    var focusedWindows = 0
    for (raw in dump.lineSequence()) {
        val line = raw.trim()
        when {
            line.startsWith("* Hist") -> {
                live = null
                candidate = history.matchEntire(line)?.let { activity.matchEntire(it.groupValues[1]) }
                val id = candidate?.groupValues?.get(4)?.toIntOrNull()
                if (id == null || id <= 0 || !visited.add(id)) candidate = null
            }
            line.startsWith("app=") && candidate != null -> {
                val (record, owner, name, task) = candidate.destructured
                candidate = null
                val component = shortName(name)
                if (owner != "$user" || component != PATCH && component != GAME) continue
                val (pid, pkg) = process.matchEntire(line)?.destructured ?: continue
                if (pkg != component.substringBefore('/') || (pid.toIntOrNull() ?: 0) <= 0) continue
                live = LiveTask(task.toInt(), record, pid.toInt())
                tasks.getOrPut(component) { mutableListOf() }.add(live)
            }
            line.startsWith("state=") && live != null -> {
                if (!line.contains("finishing=true")) lifecycle[live] = line.substringAfter('=').substringBefore(' ')
                live = null
            }
            line.startsWith("mFocusedApp=") -> {
                focusedApps++
                focused = activity.matchEntire(line.substringAfter('='))
            }
            line.startsWith("mCurrentFocus=") -> {
                focusedWindows++
                focusWindow = window.matchEntire(line)
            }
        }
    }
    val front = focused?.let {
        val (record, owner, name, task) = it.destructured
        val component = shortName(name)
        val win = focusWindow?.groupValues
        tasks[component]?.singleOrNull()?.takeIf { taskInfo ->
            focusedApps == 1 && focusedWindows == 1 && owner == "$user" && win != null && win[1] == owner && shortName(win[2]) == component &&
                record == taskInfo.record && task == taskInfo.id.toString() && lifecycle[taskInfo] == "RESUMED"
        }
    }
    val paused = lifecycle.entries.singleOrNull { it.value == "PAUSED" || it.value == "STOPPED" }?.key
    return TaskSnapshot(tasks[PATCH]?.singleOrNull(), tasks[GAME]?.singleOrNull(), front, paused)
}

/** One session, two focus changes. No task id, component or command comes from Binder. */
internal class GameTaskHandoff(
    private val snapshot: () -> TaskSnapshot,
    private val interactive: () -> Boolean,
    private val focus: (Int) -> Unit,
    private val pause: (Long) -> Unit = { Thread.sleep(it) }
) {
    private lateinit var patch: LiveTask
    private lateinit var game: LiveTask

    fun launch(start: () -> Boolean): Boolean {
        val state = snapshot()
        patch = checkNotNull(state.patch?.takeIf { it == state.focused && interactive() }) {
            "無法確認 LCPatch 前景，請解鎖後重試或手動套用"
        }
        if (!start()) return false
        // Wait for the cold-start window, never issue another launch. Bind now,
        // not when the download finally overwrites a file up to two minutes later.
        var first: LiveTask? = null
        repeat(16) {
            val current = snapshot()
            check(current.patch == patch && interactive()) { "已鎖定或 LCPatch 任務已變更，已停止自動套用" }
            val running = current.game
            if (running != null) {
                check(running.id != patch.id && (first == null || first == running)) { "遊戲任務已變更，已停止自動套用" }
                first = running
                if (running == current.focused) {
                    game = running
                    return true
                }
            }
            pause(250)
        }
        error("無法確認遊戲已進入前景，已停止自動套用")
    }

    fun parkGame() {
        val state = snapshot()
        check(game == state.game && game == state.focused && patch == state.patch && patch == state.paused && interactive()) {
            "遊戲不在前景、已鎖定或任務已變更，已停止自動套用"
        }
        focus(patch.id)
    }

    fun checkParked() {
        val state = snapshot()
        check(patch == state.focused && patch == state.patch && game == state.game && game == state.paused && interactive()) {
            "無法確認 LCPatch 在前景及原遊戲已暫停，已停止自動套用"
        }
    }

    fun returnToGame() {
        checkParked()
        focus(game.id)
        // Shell success alone doesn't prove the task moved. Never retry the move.
        repeat(4) {
            pause(200)
            if (snapshot().focused == game && interactive()) return
        }
        error("無法確認已返回原遊戲")
    }

    companion object {
        fun stellar(user: Int, interactive: () -> Boolean) = GameTaskHandoff(
            snapshot = { taskSnapshot(output(ProcessBuilder("/system/bin/dumpsys", "-t", "2", "activity", "activities")), user) },
            interactive = interactive,
            focus = { id -> output(ProcessBuilder("/system/bin/am", "task", "focus", id.toString())) }
        )

        // Drain concurrently: an activity dump easily exceeds a pipe buffer. Never
        // log the dump or pass it back to the app, even on timeout or denial.
        private fun output(command: ProcessBuilder): String {
            val child = command.redirectErrorStream(true).start()
            val read = FutureTask { child.inputStream.bufferedReader().use { it.readText() } }
            thread(isDaemon = true) { read.run() }
            try {
                val result = read.get(3, TimeUnit.SECONDS)
                check(child.waitFor(1, TimeUnit.SECONDS) && child.exitValue() == 0)
                return result
            } catch (_: Exception) {
                error("Stellar 無法確認或切換遊戲任務，請手動套用")
            } finally {
                if (child.isAlive) child.destroyForcibly()
            }
        }
    }
}
