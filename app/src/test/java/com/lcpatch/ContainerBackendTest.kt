package com.lcpatch

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ContainerBackendTest {
    @Test fun suspendedOperationsBlockModeChangesAndReleaseOnFailure() {
        PatchOperationGate.begin {}
        try {
            assertThrows(IllegalStateException::class.java) { PatchOperationGate.change { error("must not run") } }
        } finally { PatchOperationGate.end() }
        var changed = false
        PatchOperationGate.change { changed = true }
        assertTrue(changed)
        assertThrows(IllegalStateException::class.java) { PatchOperationGate.begin { error("stale mode") } }
        PatchOperationGate.change { changed = false }
        assertFalse(changed)
    }
    private fun temp(action: (File) -> Unit) {
        val root = Files.createTempDirectory("container-backend").toFile()
        try { action(root) } finally { root.deleteRecursively() }
    }

    @Test fun legacyModeDefaultsAndSavedChoice() {
        assertEquals(PatchMode.STELLAR_NATIVE, PatchMode.resolve(null, null, false))
        assertEquals(PatchMode.ROOT_LSPOSED, PatchMode.resolve(null, null, true))
        assertEquals(PatchMode.STELLAR_NATIVE, PatchMode.resolve(null, false, true))
        assertEquals(PatchMode.ROOT_LSPOSED, PatchMode.resolve(null, true, false))
        assertEquals(PatchMode.CONTAINER, PatchMode.resolve("CONTAINER", true, true))
        assertEquals(PatchMode.ROOT_LSPOSED, PatchMode.resolve("unknown", true, false))
        assertTrue(PatchMode.CONTAINER.fullTranslation)
        assertTrue(PatchMode.ROOT_LSPOSED.fullTranslation)
        assertFalse(PatchMode.STELLAR_NATIVE.fullTranslation)
    }

    @Test fun replaceDisableRestoreAndApplyWhileDisabled() = temp { root ->
        val files = ContainerFiles(root)
        val source = File(root, "source").apply { mkdirs() }
        File(source, "JP_Test.json").writeText("old")
        File(source, "ChineseFont.ttf").writeBytes(ByteArray(16))
        files.install(source, true)
        files.setEnabled(false)
        assertFalse(files.runtime.exists())
        assertEquals("old", File(files.disabled, "JP_Test.json").readText())
        File(source, "JP_Test.json").writeText("new")
        files.install(source, false)
        files.setEnabled(true)
        assertFalse(files.disabled.exists())
        assertEquals("new", File(files.runtime, "JP_Test.json").readText())
        assertTrue(files.runtime.canonicalPath.startsWith(root.canonicalPath))
    }

    @Test fun invalidReplacementPreservesActivePack() = temp { root ->
        val files = ContainerFiles(root)
        val good = File(root, "good").apply { mkdirs() }
        File(good, "KR_Test.json").writeText("old")
        files.install(good, true)
        val empty = File(root, "empty").apply { mkdirs() }
        assertThrows(IllegalStateException::class.java) { files.install(empty, true) }
        assertEquals("old", File(files.runtime, "KR_Test.json").readText())
    }

    @Test fun failureToStopGamePreservesPublishedRuntime() = temp { root ->
        val files = ContainerFiles(root)
        val source = File(root, "source").apply { mkdirs() }
        File(source, "EN_Test.json").writeText("old")
        files.install(source, true)
        File(source, "EN_Test.json").writeText("new")
        assertThrows(IllegalStateException::class.java) { files.install(source, true) { error("game still running") } }
        assertEquals("old", File(files.runtime, "EN_Test.json").readText())
        assertThrows(IllegalStateException::class.java) { files.setEnabled(false) { error("game still running") } }
        assertTrue(files.runtime.isDirectory)
        assertFalse(files.disabled.exists())
    }

    @Test fun interruptedRenameRestoresPriorGeneration() = temp { root ->
        val target = File(root, "runtime")
        val previous = File(root, ".runtime.old").apply { mkdirs() }
        File(previous, "old").writeText("old")
        assertThrows(Exception::class.java) { ContainerFiles.replaceDirectory(File(root, "missing"), target) }
        assertEquals("old", File(target, "old").readText())
    }

    private fun apk(file: File, entries: Map<String, String>): File {
        ZipOutputStream(file.outputStream()).use { zip -> entries.forEach { (name, bytes) ->
            zip.putNextEntry(ZipEntry(name)); zip.write(bytes.toByteArray()); zip.closeEntry()
        } }
        return file
    }

    @Test fun splitLibrariesAndSameSizeCorruptionAreRepaired() = temp { root ->
        val base = apk(File(root, "base.apk"), mapOf("assets/foo" to "base"))
        val split = apk(File(root, "split.apk"), mapOf("lib/arm64-v8a/libil2cpp.so" to "core", "lib/arm64-v8a/libunity.so" to "game"))
        val target = File(root, "lib")
        val deployment = ContainerNativeLibraries(target)
        assertFalse(deployment.isComplete(listOf(base, split)))
        deployment.ensure(listOf(base, split))
        assertTrue(deployment.isComplete(listOf(base, split)))
        File(target, "libunity.so").writeText("xxxx")
        assertFalse(deployment.isComplete(listOf(base, split)))
        deployment.ensure(listOf(base, split))
        assertEquals("game", File(target, "libunity.so").readText())
    }

    @Test fun missingOrDuplicateCoreNeverReplacesWorkingLibraries() = temp { root ->
        val target = File(root, "lib").apply { mkdirs() }
        File(target, "old.so").writeText("preserve")
        val bad = apk(File(root, "bad.apk"), mapOf("lib/armeabi-v7a/libil2cpp.so" to "wrong ABI"))
        assertThrows(IllegalArgumentException::class.java) { ContainerNativeLibraries(target).ensure(listOf(bad)) }
        val core = apk(File(root, "core.apk"), mapOf("lib/arm64-v8a/libil2cpp.so" to "x", "lib/arm64-v8a/libunity.so" to "y"))
        assertThrows(IllegalArgumentException::class.java) { ContainerNativeLibraries(target).ensure(listOf(core, core)) }
        assertEquals("preserve", File(target, "old.so").readText())
    }

    @Test fun sourceIdentityDetectsBaseSplitContentAndInstallationPath() = temp { root ->
        val base = File(root, "base.apk").apply { writeText("base") }
        val split = File(root, "split.apk").apply { writeText("AAAA") }
        val identity = containerApkIdentity(listOf(base, split))
        val timestamp = split.lastModified()
        split.writeText("BBBB"); split.setLastModified(timestamp)
        assertNotEquals(identity, containerApkIdentity(listOf(base, split)))
        val moved = File(root, "base-moved.apk"); base.copyTo(moved)
        assertNotEquals(containerApkIdentity(listOf(base, split)), containerApkIdentity(listOf(moved, split)))
    }

    @Test fun containerDiagnosticsNeverCallsPrivilegedRunner() = temp { root ->
        val log = File(root, "native.log").apply { writeText("123|INFO|core.start|pid=1") }
        val collector = GameDiagnosticCollector { error("Root/Stellar must never be invoked") }
        val sections = collector.collect(PatchMode.CONTAINER, log)
        assertEquals("123|INFO|core.start|pid=1", sections.single { it.source == "原生模組事件" }.text)
        assertTrue(sections.filter { it.source != "原生模組事件" }.all { it.status == DiagnosticStatus.SKIPPED })
    }
}
