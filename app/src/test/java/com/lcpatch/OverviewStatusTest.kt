package com.lcpatch

import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverviewStatusTest {
    private val state = OverviewUiState("尚未選擇", "", "日本語", false, false, true, "1.0", false,
        "已啟用", "已授權", "服務狀態：未授權", false, false, 0, "")

    @Test fun accessReflectsTheCurrentServiceAndScope() {
        assertEquals(AccessStatus("未授權", false), state.accessStatus())
        for (label in listOf("未啟動", "未啟動或相容層未開啟")) {
            assertEquals(AccessStatus(label), state.copy(loadStatus = "服務狀態：$label").accessStatus())
        }
        val root = state.copy(rootMode = true)
        assertEquals(AccessStatus("已授權", true), root.accessStatus())
        assertTrue(root.copy(rootStatus = "正在請求").accessStatus().loading)
        assertTrue(root.copy(scopeStatus = "正在連接").accessStatus().loading)
        assertEquals("尚未連接", root.copy(scopeStatus = "尚未連接").accessStatus().label)
        assertEquals("尚未授權遊戲", root.copy(scopeStatus = "尚未授權遊戲").accessStatus().label)
    }

    @Test fun detailsUseTheSelectedVersionUntilAPackIsApplied() {
        val pack = DownloadedTranslation("測試", "test", version = "v3")
        assertEquals("尚未選擇漢化包", state.translationDetails(null))
        assertEquals("版本 v3；尚未套用", state.translationDetails(pack))
        assertEquals("版本 v2；已套用", state.copy(name = "原版", enabled = true, packVersion = "v2").translationDetails(pack))
        assertEquals("內容識別 0123456789abcdef", packMenuVersion("sha256:" + "0123456789abcdef".repeat(4)))
        assertEquals("v3", packMenuVersion(pack.version))
    }

    @Test fun onlyAbsentOrEmptyDirectoriesYieldEmptyLists() {
        val directory = Files.createTempDirectory("packs").toFile()
        val root = directory.resolve("library")
        try {
            val storage = LocalPackStorage(root)
            assertTrue(storage.downloaded().isEmpty())
            assertTrue(root.mkdir())
            assertTrue(storage.downloaded().isEmpty())
            assertTrue(root.delete())
            root.writeText("invalid")
            assertTrue(runCatching { storage.downloaded() }.exceptionOrNull() is IOException)
        } finally {
            root.delete()
            directory.delete()
        }
    }

    @Test fun summaryPreservesUnrelatedMessages() {
        assertEquals("已完成", logSummary("已完成"))
        assertEquals("網路連線逾時，請稍後重試。", logSummary("java.net.SocketTimeoutException: timeout"))
    }
}
