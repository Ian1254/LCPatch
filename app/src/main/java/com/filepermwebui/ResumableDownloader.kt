package com.lcpatch

import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import kotlin.coroutines.coroutineContext

internal data class DownloadResult(
    val bytes: Long,
    val total: Long
)

private fun HttpURLConnection.validResume(offset: Long): Boolean {
    if (responseCode != HttpURLConnection.HTTP_PARTIAL || offset <= 0) return false
    val header = getHeaderField("Content-Range") ?: return false
    val match = Regex("bytes ([0-9]+)-([0-9]+)/([0-9]+)", RegexOption.IGNORE_CASE).matchEntire(header.trim())
        ?: return false
    val start = match.groupValues[1].toLongOrNull() ?: return false
    val end = match.groupValues[2].toLongOrNull() ?: return false
    val total = match.groupValues[3].toLongOrNull() ?: return false
    return start == offset && end >= start && end == total - 1 &&
        (contentLengthLong < 0 || contentLengthLong == total - offset)
}

internal suspend fun downloadResumable(
    url: String,
    part: File,
    displayName: String,
    progress: suspend (TransferProgress) -> Unit,
    accept: String? = null,
    maxBytes: Long = Long.MAX_VALUE
): DownloadResult {
    var existing = part.takeIf { it.exists() }?.length() ?: 0L
    var connection = HttpClient.open(url, existing.takeIf { it > 0L }, accept = accept)
    try {
        val resumed = connection.validResume(existing)
        if (!resumed) {
            if (existing > 0 && connection.responseCode != HttpURLConnection.HTTP_OK) {
                connection.disconnect()
                connection = HttpClient.open(url, accept = accept)
            }
            require(connection.responseCode == HttpURLConnection.HTTP_OK) { "伺服器未傳回完整檔案" }
            existing = 0L
        }
        val total = if (resumed) connection.getHeaderField("Content-Range").trim().substringAfter('/').toLong()
            else connection.contentLengthLong
        require(total <= maxBytes) { "漢化包超過預期大小" }
        var bytes = existing
        var lastBytes = bytes
        var lastTime = System.nanoTime()
        connection.inputStream.use { input ->
            FileOutputStream(part, resumed).buffered().use { target ->
                val buffer = ByteArray(256 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    require(count <= maxBytes - bytes) { "漢化包超過預期大小" }
                    target.write(buffer, 0, count)
                    bytes += count
                    val now = System.nanoTime()
                    if (now - lastTime >= 500_000_000L) {
                        val speed = ((bytes - lastBytes) * 1_000_000_000L /
                            (now - lastTime)).coerceAtLeast(0L)
                        progress(TransferProgress(displayName, bytes, total, speed))
                        lastBytes = bytes
                        lastTime = now
                    }
                }
            }
        }
        check(total < 0 || bytes == total) { "下載不完整，請重試" }
        return DownloadResult(bytes, total)
    } finally {
        connection.disconnect()
    }
}
