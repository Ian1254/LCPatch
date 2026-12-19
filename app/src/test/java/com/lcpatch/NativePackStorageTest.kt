package com.lcpatch

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipInputStream

class NativePackStorageTest {
    private val jp = OverrideLanguage("jp", "日本語", "JP")

    @Test fun readingOnePackLeavesItsMetadataAndOtherPacksAlone() {
        val root = Files.createTempDirectory("native-lookup").toFile()
        try {
            val packs = LocalPackStorage(root)
            val selected = File(root, "chosen").apply { mkdirs() }
            val other = File(root, "other").apply { mkdirs() }
            ensurePackIdentity(selected, version = "123")
            val metadata = File(selected, ".lcpatch-upstream.json")
            assertTrue(metadata.setLastModified(1600000000000L))
            val before = metadata.lastModified()
            assertEquals("123", packs.read(selected.absolutePath).version)
            assertEquals(before, metadata.lastModified())
            assertTrue(other.list().orEmpty().isEmpty())
            assertThrows(IllegalArgumentException::class.java) { packs.read(root.absolutePath) }
        } finally { root.deleteRecursively() }
    }

    @Test fun nativeFilesUseTheGameResourcesPathRatherThanTheHookCache() {
        assertEquals("Android/data/com.ProjectMoon.LimbusCompany/files/Assets/Resources_moved/Localize/jp", nativeExportPath(jp))
        assertEquals("Android/data/com.ProjectMoon.LimbusCompany/files/Assets/Resources_moved/Localize/kr",
            nativeExportPath(OverrideLanguage("kr", "한국어", "KR")))
        assertThrows(IllegalArgumentException::class.java) { nativeExportPath(OverrideLanguage("en", "English", "EN")) }
    }

    @Test fun wrongLanguageAndRootPacksCannotBeLoadedAsNativeJapanese() {
        val root = Files.createTempDirectory("native-format").toFile()
        try {
            File(root, "cn").mkdirs()
            assertThrows(IllegalStateException::class.java) { nativeLanguageSource(root, jp) }
            File(root, "kr").mkdirs()
            assertThrows(IllegalStateException::class.java) { nativeLanguageSource(root, jp) }
            val source = File(root, "jp").apply { mkdirs() }
            assertEquals(source, nativeLanguageSource(root, jp))
        } finally { root.deleteRecursively() }
    }

    @Test fun failedPackPreparationDoesNotEraseThePreviousDownload() {
        val root = Files.createTempDirectory("native-storage").toFile()
        try {
            val store = LocalPackStorage(File(root, "packs"))
            val source = File(root, "source").apply { mkdirs() }
            File(source, "JP_Test.json").writeText("原有漢字")
            val saved = store.replace(source, "pack")
            assertThrows(Exception::class.java) { store.replace(File(root, "missing"), "pack") }
            assertEquals("原有漢字", File(saved, "JP_Test.json").readText())
            assertEquals(listOf(saved), store.list())
            assertThrows(IllegalArgumentException::class.java) { store.replace(source, "..") }
        } finally { root.deleteRecursively() }
    }

    @Test fun interruptedReplacementRestoresTheLastPublishedPackOnReopen() {
        val root = Files.createTempDirectory("native-interrupted").toFile()
        try {
            val packs = File(root, "packs")
            val source = File(root, "source")
            val path = "Localize/jp/JP_Test.json"
            val json = File(source, path).apply { requireNotNull(parentFile).mkdirs(); writeText("{\"v\":1}") }
            val saved = LocalPackStorage(packs).replace(source, "pack")

            // Simulate process death between target -> old and next -> target.
            json.writeText("{\"v\":2}")
            source.copyRecursively(File(packs, ".pack.next"))
            assertTrue(saved.renameTo(File(packs, ".pack.old")))

            val reopened = LocalPackStorage(packs)
            assertEquals(listOf(saved.absolutePath), reopened.downloaded().map { it.path })
            val staged = File(root, "staged")
            reopened.stage(saved.absolutePath, staged)
            assertEquals("{\"v\":1}", File(staged, path).readText())
            reopened.replace(source, "pack")
            assertEquals("{\"v\":2}", File(saved, path).readText())
        } finally { root.deleteRecursively() }
    }

    @Test fun reopeningNeverReplacesALivePackOrPublishesStagingAlone() {
        val root = Files.createTempDirectory("native-uncommitted").toFile()
        try {
            val packs = File(root, "packs")
            val source = File(root, "source").apply { mkdirs() }
            File(source, "JP_Test.json").writeText("live")
            val saved = LocalPackStorage(packs).replace(source, "pack")
            File(packs, ".pack.old").mkdirs()
            File(packs, ".other.next").mkdirs()
            assertEquals(listOf(saved), LocalPackStorage(packs).list())
            assertEquals("live", File(saved, "JP_Test.json").readText())
        } finally { root.deleteRecursively() }
    }

    @Test fun directOperationsRecoverWithoutListingFirst() {
        val root = Files.createTempDirectory("native-direct").toFile()
        try {
            val packs = File(root, "packs")
            val store = LocalPackStorage(packs)
            val saved = File(packs, "pack").apply { mkdirs() }
            val old = File(packs, ".pack.old")
            ensurePackIdentity(saved, version = "123")
            assertTrue(saved.renameTo(old))
            assertEquals("123", store.read(saved.path).version)
            assertTrue(saved.renameTo(old))
            val staged = File(root, "staged")
            store.stage(saved.path, staged)
            assertEquals("123", readLocalPackVersion(staged))
            assertTrue(saved.renameTo(old))
            assertThrows(Exception::class.java) { store.replace(File(root, "missing"), "pack") }
            assertEquals("123", readLocalPackVersion(saved))
        } finally { root.deleteRecursively() }
    }

    @Test fun deletingWithABackupCannotResurrectThePack() {
        val packs = Files.createTempDirectory("native-delete").toFile()
        try {
            val store = LocalPackStorage(packs)
            val saved = File(packs, "pack")
            for (live in listOf(true, false)) {
                if (live) assertTrue(saved.mkdir())
                assertTrue(File(packs, ".pack.old").mkdir())
                store.delete(saved.path)
                assertTrue(LocalPackStorage(packs).list().isEmpty())
            }
        } finally { packs.deleteRecursively() }
    }

    @Test fun exportedZipPreservesJapaneseGlyphsAndGameNativeLayout() {
        val root = Files.createTempDirectory("native-export").toFile()
        try {
            val path = "${nativeExportPath(jp)}/JP_Test.json"
            File(root, path).apply { requireNotNull(parentFile).mkdirs(); writeText("{\"content\":\"戦闘\"}") }
            val bytes = ByteArrayOutputStream()
            kotlinx.coroutines.runBlocking { zipDirectory(root, bytes) }
            ZipInputStream(bytes.toByteArray().inputStream()).use { zip ->
                assertEquals(path, zip.nextEntry.name)
                assertEquals("{\"content\":\"戦闘\"}", zip.readBytes().toString(Charsets.UTF_8))
                assertNull(zip.nextEntry)
            }
        } finally { root.deleteRecursively() }
    }

    @Test fun transferNormalizesNamesWithoutOverwritingCollisions() {
        val root = Files.createTempDirectory("native-transfer").toFile()
        try {
            File(root, "sub/Story.json").apply { parentFile.mkdirs(); writeText("123") }
            File(root, "LICENSE").writeText("skip")
            val bytes = ByteArrayOutputStream()
            kotlinx.coroutines.runBlocking { zipDirectory(root, bytes, jp) }
            ZipInputStream(bytes.toByteArray().inputStream()).use { zip ->
                assertEquals("sub/JP_Story.json", zip.nextEntry.name)
                assertEquals("123", String(zip.readBytes()))
                assertNull(zip.nextEntry)
            }
            File(root, "sub/KR_Story.json").writeText("456")
            assertThrows(IllegalArgumentException::class.java) {
                kotlinx.coroutines.runBlocking { zipDirectory(root, ByteArrayOutputStream(), jp) }
            }
        } finally { root.deleteRecursively() }
    }

    @Test fun namesCannotAddressParentOrHiddenTransactionDirectories() {
        listOf(".", "..", ".next", "...").forEach { assertEquals("translation", safePackName(it)) }
        assertEquals("pack_name", safePackName("pack/name"))
        assertEquals("pack_name", safePackName("pack\\name"))
        assertEquals("繁體日語", safePackName("繁體日語"))
    }
}
