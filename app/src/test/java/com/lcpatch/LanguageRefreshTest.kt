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
