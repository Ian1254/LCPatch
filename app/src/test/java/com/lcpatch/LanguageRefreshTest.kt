package com.lcpatch

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LanguageRefreshTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun fastProbeParksOnceBeforeTheFullScanButStillWaitsForLaterWrites() {
        val ui = folder.newFile("JP_MainUIText.json").apply { writeText("old") }
        val other = folder.newFile("JP_Story.json").apply { writeText("before") }
        var ms = 0L
        val parked = mutableListOf<Long>()
        awaitLanguageRefresh(listOf(other, ui), { true }, { ms }, { duration ->
            ms += duration
            when (ms) {
                100L -> ui.writeText("updated")
                850L -> other.writeText("another batch")
                1600L -> ui.writeText("final")
            }
        }, onReplacement = { parked.add(ms) })
        assertEquals(listOf(100L), parked)
        assertTrue(ms >= 3850L)
    }

    @Test fun cannotPublishWhenFileSeenOnlyByFastProbeDisappears() {
        val ui = java.io.File(folder.root, "JP_MainUIText.json")
        val other = folder.newFile("JP_Story.json").apply { writeText("before") }
        var ms = 0L
        assertThrows(IllegalStateException::class.java) {
            awaitLanguageRefresh(listOf(ui, other), { ui.writeText("first batch"); true }, { ms }, { ms += it }, 4000L) {
                assertTrue(ui.delete())
                other.writeText("second batch")
            }
        }
        assertEquals(4000L, ms)
    }

    @Test fun customPackFallbackDoesNotSwitchOnDeletionOrTimeout() {
        val file = folder.newFile("JP_Custom.json").apply { writeText("before") }
        var ms = 0L
        val parked = mutableListOf<Long>()
        awaitLanguageRefresh(listOf(file), { true }, { ms }, { duration ->
            ms += duration
            if (ms == 1200L) assertTrue(file.delete())
            if (ms == 2400L) file.writeText("after")
        }, onReplacement = { parked.add(ms) })
        assertEquals(listOf(2400L), parked)
        assertThrows(IllegalStateException::class.java) {
            awaitLanguageRefresh(listOf(file), { true }, { ms }, { ms += it }, 1500L) { parked.add(ms) }
        }
        assertEquals(1, parked.size)
    }

    @Test fun fallbackParksAtFirstReplacementBeforeReadingRemainingDestinations() {
        val first = folder.newFile("JP_First.json").apply { writeText("old") }
        val later = folder.newFile("JP_Later.json").apply { writeText("before") }
        var ms = 0L
        val parked = mutableListOf<Long>()
        awaitLanguageRefresh(listOf(first, later), {
            first.writeText("download")
            // A premature read of the second destination would fail the scan.
            assertTrue(later.delete() && later.mkdir())
            true
        }, { ms }, { ms += it }, onReplacement = {
            parked.add(ms)
            assertTrue(later.delete())
            later.writeText("finished")
        })
        assertEquals(listOf(1200L), parked)
        assertTrue(ms >= 3450L)
    }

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
