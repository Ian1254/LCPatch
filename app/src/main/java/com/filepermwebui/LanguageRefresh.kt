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
    timeoutMs: Long = 120_000,
    onReplacement: (() -> Unit)? = null
) {
    val initial = files.map(::stamp)
    val seen = BooleanArray(files.size) { initial[it] != null }
    val probe = files.indexOfFirst { it.name == "JP_MainUIText.json" }
    check(launch()) { "無法啟動遊戲，請在 LCPatch 前景重新啟動" }
    val start = clock()
    var previous = initial
    var lastChange = start
    var changed = false
    var stable = 0
    var pending = onReplacement
    fun observe(index: Int): ResourceStamp? {
        val sample = stamp(files[index]) ?: return null
        seen[index] = true
        if (pending != null && sample != initial[index] && clock() - start < timeoutMs) {
            pending?.invoke()
            pending = null
        }
        return sample
    }
    while (clock() - start < timeoutMs) {
        val nextScan = minOf(clock() + if (changed) 750L else 1200L, start + timeoutMs)
        // Poll just one destination on the fast path. Custom packs without it still
        // trigger on the first replacement found by the periodic full scan.
        while (true) {
            val remaining = nextScan - clock()
            if (remaining <= 0) break
            if (pending == null || probe < 0) {
                pause(remaining)
                break
            }
            pause(minOf(100L, remaining))
            if (clock() - start >= timeoutMs) break
            observe(probe)
            if (pending == null) break
        }
        if (clock() - start >= timeoutMs) break
        // A full scan on emulated storage can itself outlast the extraction.
        // Check the probe between batches and act on the first changed file.
        val current = files.indices.map { i ->
            if (pending != null && probe >= 0 && i > 0 && i % 64 == 0) observe(probe)
            observe(i)
        }
        if (current != previous) {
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
