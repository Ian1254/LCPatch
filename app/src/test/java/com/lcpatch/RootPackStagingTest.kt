package com.lcpatch

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class RootPackStagingTest {
    private val windows = System.getProperty("os.name").orEmpty().startsWith("Windows")
    private val shell = System.getenv("LCPATCH_TEST_SHELL") ?: "/bin/sh"

    private fun execute(command: String): Pair<Int, String> {
        assumeTrue("A POSIX shell is required for real copy regression tests", File(shell).isFile)
        // Keep real rm/mkdir/cp. Windows has no Android ownership/SELinux model;
        // POSIX hosts may have different numeric UID/GID values, unlike Android Apps.
        val prefix = if (windows) "PATH=/usr/bin:${'$'}PATH; export PATH; chown() { :; }; chmod() { :; }; " else """
            chown() {
                test "${'$'}{2%%:*}" = "${'$'}(id -u)" &&
                command chown "${'$'}1" "${'$'}(id -u):${'$'}(id -g)" "${'$'}3"
            };
        """.trimIndent()
        val process = ProcessBuilder(shell, "-c", prefix + command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        return process.waitFor() to output
    }

    private fun copy(source: File, target: File, staging: File) {
        val uid = if (windows) 0 else execute("id -u").second.trim().toInt()
        val (code, output) = execute(rootPackStagingCommand(source, target, staging, uid))
        assertEquals(output, 0, code)
    }

    private fun pack(directory: File, version: String, vararg files: String) {
        directory.mkdirs()
        File(directory, ".lcpatch-upstream.json").writeText("""{"schema":1,"version":"$version"}""")
        files.forEach { name -> File(directory, "Localize/cn/$name").apply {
            parentFile!!.mkdirs()
            writeText("""{"version":"$version"}""")
        } }
    }

    @Test fun repeatedApplyReplacesStaleMetadataAndBytesWithoutNestingTheNewPack() {
        val root = Files.createTempDirectory("lcpatch-staging-").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val source = File(root, "零協會's pack")
            val target = File(staging, "零協會's.raw")
            pack(source, "2026111901", "JP_Story.json", "JP_Removed.json")
            copy(source, target, staging)
            assertEquals("2026111901", readLocalPackVersion(target))

            source.deleteRecursively()
            pack(source, "2026112801", "JP_Story.json", "JP_New.json")
            copy(source, target, staging)
            val copiedVersion = readLocalPackVersion(target)
            requireSourcePackVersion("2026112801", copiedVersion)
            assertEquals("2026112801", copiedVersion)
            assertTrue(File(target, "Localize/cn/JP_Story.json").readText().contains("2026112801"))
            assertTrue(File(target, "Localize/cn/JP_New.json").isFile)
            assertFalse(File(target, "Localize/cn/JP_Removed.json").exists())
            assertFalse(File(target, source.name).exists())
            // App-owned staging must remain editable for PUA conversion and cleanup.
            File(target, ".lcpatch-pua").writeText("1")
            assertTrue(target.deleteRecursively())
        } finally { root.deleteRecursively() }
    }

    @Test fun missingSourceCannotReuseAnOldSnapshotAsASuccessfulCopy() {
        val root = Files.createTempDirectory("lcpatch-missing-").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val target = File(staging, "pack.raw")
            pack(target, "2026111901", "JP_Story.json")
            val uid = if (windows) 0 else execute("id -u").second.trim().toInt()
            val (code, _) = execute(rootPackStagingCommand(File(root, "missing"), target, staging, uid))
            assertNotEquals(0, code)
            assertEquals("2026111901", readLocalPackVersion(target))
            assertThrows(IllegalArgumentException::class.java) {
                requireSourcePackVersion("2026112801", readLocalPackVersion(target))
            }
        } finally { root.deleteRecursively() }
    }

    @Test fun cleanupCannotTargetTheStagingRootOrAnotherDirectory() {
        val root = Files.createTempDirectory("lcpatch-boundary-").toFile()
        try {
            val staging = File(root, "staging").apply { mkdirs() }
            val source = File(root, "source").apply { mkdirs() }
            listOf(staging, root, File(root, "outside"), File(staging, "../outside")).forEach { target ->
                assertThrows(IllegalArgumentException::class.java) {
                    rootPackStagingCommand(source, target, staging, 10000)
                }
            }
            val target = File(staging, "pack.raw")
            listOf(target, File(target, "nested"), staging).forEach { overlapping ->
                assertThrows(IllegalArgumentException::class.java) {
                    rootPackStagingCommand(overlapping, target, staging, 10000)
                }
            }
            if (!windows) {
                val sibling = File(staging, "keep").apply { mkdirs() }
                File(sibling, "sentinel").writeText("keep")
                val link = File(staging, "linked.raw")
                Files.createSymbolicLink(link.toPath(), sibling.toPath())
                assertThrows(IllegalArgumentException::class.java) {
                    rootPackStagingCommand(source, link, staging, 10000)
                }
                assertEquals("keep", File(sibling, "sentinel").readText())
                Files.delete(link.toPath())
            }
        } finally { root.deleteRecursively() }
    }
}
