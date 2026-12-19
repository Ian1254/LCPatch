package com.lcpatch

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LanguageRefreshTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun waitsForBothBatchesAndForDeletedFileToReturn() {
        val first = folder.newFile("JP_First.json").apply { writeText("old") }
        val second = folder.newFile("JP_Second.json").apply { writeText("old") }
        var tick = 0
        var ms = 0L
        awaitLanguageRefresh(listOf(first, second), { true }, { ms }, { duration ->
            ms += duration
            when (++tick) {
                1 -> first.writeText("new download")
                3 -> assertTrue(second.delete())
                8 -> second.writeText("new batch")
                9 -> first.writeText("finished")
            }
        })
        assertTrue(tick >= 12)
    }

    @Test fun waitsForANewFileThatDisappearsDuringDownload() {
        val first = folder.newFile("JP_First.json")
        val second = java.io.File(folder.root, "JP_New.json")
        val optional = java.io.File(folder.root, "JP_Optional.json")
        var tick = 0
        var ms = 0L
        awaitLanguageRefresh(listOf(first, second, optional), { true }, { ms }, { duration ->
            ms += duration
            when (++tick) {
                1 -> { first.writeText("new"); second.writeText("temporary") }
                2 -> assertTrue(second.delete())
                7 -> second.writeText("complete")
            }
        })
        assertTrue(tick >= 10)
        assertEquals("complete", second.readText())
        assertFalse(optional.exists())
    }

    @Test fun cannotPublishAfterTimeoutDuringStabilityCheck() {
        val first = folder.newFile("KR_First.json")
        var ms = 0L
        assertThrows(IllegalStateException::class.java) {
            awaitLanguageRefresh(listOf(first), { true }, { ms }, { duration ->
                if (ms == 0L) first.writeText("download")
                ms += duration
            }, 3300L)
        }
        assertEquals(3300L, ms)
    }

    @Test fun noUpdateAndFailedLaunchDoNotTriggerAWrite() {
        val file = folder.newFile("KR_Test.json").apply { writeText("original") }
        var ms = 0L
        assertThrows(IllegalStateException::class.java) {
            awaitLanguageRefresh(listOf(file), { false }, { ms }, { ms += it })
        }
        assertEquals(0L, ms)
        assertThrows(IllegalStateException::class.java) {
            awaitLanguageRefresh(listOf(file), { true }, { ms }, { ms += it }, 5000)
        }
        assertEquals("original", file.readText())
    }
}
