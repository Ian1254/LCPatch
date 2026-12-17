package com.lcpatch

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ContainerModeIntegrationTest {
    @Test fun threeModesKeepDistinctLabelsAndCapabilities() {
        assertEquals(listOf("無 Root（Stellar）", "容器（免 Root）", "Root ＋ LSPosed"), PatchMode.entries.map { it.label })
        assertFalse(PatchMode.STELLAR_NATIVE.fullTranslation)
        assertTrue(PatchMode.CONTAINER.fullTranslation)
        assertTrue(PatchMode.ROOT_LSPOSED.fullTranslation)
    }

    @Test fun splitOrderAndEquivalentPathsDoNotCauseFalseResync() {
        val root = Files.createTempDirectory("container-splits").toFile()
        try {
            val base = File(root, "base.apk")
            val arm64 = File(root, "split_config.arm64_v8a.apk")
            val language = File(root, "split_config.jp.apk")
            val expected = listOf(base, arm64, language)
            assertTrue(containerSourcesMatch(expected, File(root, "./base.apk").path, listOf(language.path, arm64.path)))
            assertFalse(containerSourcesMatch(expected, base.path, listOf(arm64.path)))
            assertFalse(containerSourcesMatch(expected, base.path, listOf(arm64.path, language.path, File(root, "old.apk").path)))
            assertFalse(containerSourcesMatch(expected, File(root, "old-base.apk").path, listOf(arm64.path, language.path)))
            assertTrue(containerSourcesMatch(listOf(base), base.path, emptyList()))
            assertFalse(containerSourcesMatch(listOf(base), null, emptyList()))
        } finally { root.deleteRecursively() }
    }

    @Test fun readyRequiresEngineGameImportNativeAndFreshSources() {
        val ready = ContainerStatus(true, true, true, false, true)
        assertTrue(ready.ready)
        assertFalse(ready.copy(available=false).ready)
        assertFalse(ready.copy(hostInstalled=false).ready)
        assertFalse(ready.copy(imported=false).ready)
        assertFalse(ready.copy(needsSync=true).ready)
        assertFalse(ready.copy(nativeReady=false).ready)
    }
}
