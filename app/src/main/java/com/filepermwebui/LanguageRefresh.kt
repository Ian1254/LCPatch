package com.lcpatch

import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.NoSuchFileException
import java.nio.file.attribute.BasicFileAttributes
import java.nio.file.attribute.FileTime
import java.util.concurrent.TimeUnit

private data class ResourceStamp(val modified: FileTime, val size: Long, val key: Any?)

private fun stamp(file: File): ResourceStamp? = try {
    val attrs = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
    require(attrs.isRegularFile) { "語言資源不是一般檔案" }
    ResourceStamp(attrs.lastModifiedTime(), attrs.size(), attrs.fileKey())
} catch (_: NoSuchFileException) { null }

/** Only watch the selected pack's destinations. A quiet directory alone is not evidence of an update. */
internal fun awaitLanguageRefresh(
    files: List<File>, launch: () -> Boolean,
    clock: () -> Long = { TimeUnit.NANOSECONDS.toMillis(System.nanoTime()) },
    pause: (Long) -> Unit = { Thread.sleep(it) },
    timeoutMs: Long = 120_000
) {
    val initial = files.map(::stamp)
    val seen = BooleanArray(files.size) { initial[it] != null }
    check(launch()) { "無法啟動遊戲，請在 LCPatch 前景重新啟動" }
    val start = clock()
    var previous = initial
    var lastChange = start
    var changed = false
    var stable = 0
    while (clock() - start < timeoutMs) {
        val remaining = timeoutMs - (clock() - start)
        if (remaining <= 0) break
        pause(minOf(if (changed) 750L else 1200L, remaining))
        if (clock() - start >= timeoutMs) break
        val current = files.map(::stamp)
        if (current != previous) {
            for (i in current.indices) if (current[i] != null) seen[i] = true
            changed = current.indices.any { current[it] != null && current[it] != initial[it] }
            lastChange = clock()
            stable = 0
            previous = current
        } else if (changed && ++stable >= 3 && clock() - lastChange >= 2200) {
            if (current.indices.all { i ->
                current[i]?.let { it.size > 0 } ?: !seen[i]
            } && clock() - start < timeoutMs) return
        }
    }
    error("未偵測到穩定的語言檔更新，已停止本次自動套用")
}
