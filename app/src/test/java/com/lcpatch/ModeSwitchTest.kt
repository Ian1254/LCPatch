package com.lcpatch

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModeSwitchTest {
    @get:Rule val temp = TemporaryFolder()

    private fun run(plan: ModeSwitch, stop: String = "true"): Int {
        val script = plan.command(temp.root.absolutePath, stop)
        val child = ProcessBuilder("sh", "-c", script).redirectErrorStream(true).start()
        child.inputStream.bufferedReader().use { it.readText() }
        return child.waitFor()
    }

    private fun write(path: String) = File(temp.root, path).apply {
        parentFile.mkdirs()
        writeText(path)
    }

    @Test fun bothDirectoriesRoundTripWithoutTouchingDisabledPack() {
        val pack = write("Localize/cn/JP_UI.json")
        val mod = write("LCPatchMods/sound.bank")
        val disabled = write("Localize/.lcpatch-cn-disabled/backup")
        val leave = ModeSwitch(false, true, true)
        assertEquals(0, run(leave))
        assertFalse(pack.exists())
        assertFalse(mod.exists())
        assertTrue(disabled.exists())
        assertEquals(0, run(leave))
        assertEquals(0, run(leave.copy(root = true)))
        assertEquals("LCPatchMods/sound.bank", mod.readText())
        assertEquals("Localize/cn/JP_UI.json", pack.readText())
        assertTrue(disabled.exists())
    }

    @Test fun collisionAndFailedStopPreserveBothDirectories() {
        val pack = write("Localize/cn/JP_UI.json")
        val mod = write("LCPatchMods/voice.bank")
        val leave = ModeSwitch(false, true, true)
        assertNotEquals(0, run(leave, "false"))
        val old = write("LCPatchMods.mode-paused/old.bank")
        assertNotEquals(0, run(leave))
        assertTrue(old.exists() && pack.exists() && mod.exists())
    }

    @Test fun secondMoveFailureRollsBackFirstMove() {
        val pack = write("Localize/cn/JP_UI.json")
        val mod = write("LCPatchMods/voice.bank")
        val stop = """mv() { case "$1" in */LCPatchMods) return 1;; *) command mv "$@";; esac; }"""
        assertNotEquals(0, run(ModeSwitch(false, true, true), stop))
        assertTrue(pack.exists() && mod.exists())
    }

    @Test fun invalidDestinationOrBrokenLinkAbortsBeforeStoppingGame() {
        val plan = ModeSwitch(false, true, true)
        val pack = write("Localize/cn/JP_UI.json")
        val target = write("LCPatchMods.mode-paused")
        val marker = File(temp.root, "stopped")
        fun verify() {
            assertNotEquals(0, run(plan, "touch '$marker'"))
            assertFalse(marker.exists())
            assertTrue(pack.exists())
        }
        verify()
        assertTrue(target.delete())
        java.nio.file.Files.createSymbolicLink(target.toPath(), marker.toPath())
        verify()
    }

    @Test fun nothingAppliedRequiresNoRoot() {
        assertFalse(ModeSwitch(false, false, false).movesFiles)
        assertFalse(ModeSwitch(true, false, false).movesFiles)
    }
}
