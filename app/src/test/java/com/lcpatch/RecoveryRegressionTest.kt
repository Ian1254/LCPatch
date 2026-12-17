package com.lcpatch

import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class RecoveryRegressionTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun replacingLocalPackDoesNotMergeOldStagingFiles() {
        val storage = LocalPackStorage(folder.newFolder("packs"))
        val pack = folder.newFolder("source")
        val json = File(pack, "Localize/cn/Old.json")
        requireNotNull(json.parentFile).mkdirs()
        json.writeText("{}")
        val saved = storage.replace(pack, "pack")
        val target = folder.newFolder("pack.raw")
        storage.stage(saved.path, target)
        assertTrue(json.delete())
        File(pack, "Localize/cn/New.json").writeText("{}")
        storage.replace(pack, "pack")
        storage.stage(saved.path, target)
        assertFalse(File(target, "Localize/cn/Old.json").exists())
        assertTrue(File(target, "Localize/cn/New.json").isFile)
    }

    @Test fun brokenPackRemainsDeletableAndDoesNotHideOtherPacks() {
        val storage = LocalPackStorage(folder.newFolder("packs"))
        val pack = folder.newFolder("source")
        val broken = storage.replace(pack, "broken")
        File(pack, "Localize/jp").mkdirs()
        File(pack, "Localize/jp/JP_Test.json").writeText("{}")
        storage.replace(pack, "good")
        val entries = storage.downloaded()
        assertEquals(listOf("broken", "good"), entries.map { it.name })
        assertNull(entries.first().version)
        assertTrue(entries.last().version!!.startsWith("sha256:"))
        storage.delete(entries.first().path)
        assertFalse(broken.exists())
    }

    @Test fun incompleteLogLineDoesNotHideEarlierOrLaterEvents() {
        val file = folder.newFile("events.jsonl")
        file.writeText("{\"code\":\"first\"}\n{\"message\":")
        appendLogLine(file, "{\"code\":\"last\"}")
        assertEquals(listOf("first", "last"), readLogEvents(file).map { it.getString("code") })
        assertEquals(listOf("first", "last"), readLogEvents(file).map { it.getString("code") })
    }

    @Test fun rangeNotSatisfiableRestartsOnceAndReplacesThePartialFile() {
        checkDownload(416, null, "old-copy", "complete", listOf("bytes=8-", null))
    }

    @Test fun validPartialResponseKeepsThePrefix() {
        checkDownload(206, "bytes 3-7/8", "com", "plete", listOf("bytes=3-"))
    }

    @Test fun invalidPartialResponseRestartsWithoutAppendingWrongBytes() {
        checkDownload(206, "bytes 0-4/8", "com", "compl", listOf("bytes=3-", null))
    }

    private fun checkDownload(code: Int, range: String?, prefix: String, body: String, expected: List<String?>) {
        val part = folder.newFile("download.part").apply { writeText(prefix) }
        val requests = mutableListOf<String?>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/file") { exchange ->
            val requested = exchange.requestHeaders.getFirst("Range")
            requests.add(requested)
            if (requested != null && range != null) exchange.responseHeaders.set("Content-Range", range)
            val bytes = (if (requested == null) "complete" else body).toByteArray()
            exchange.sendResponseHeaders(if (requested == null) 200 else code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val result = runBlocking {
                downloadResumable("http://127.0.0.1:${server.address.port}/file", part, "file", {})
            }
            assertEquals(expected, requests)
            assertEquals("complete", part.readText())
            assertEquals(8L, result.bytes)
        } finally { server.stop(0) }
    }
}
