package com.lcpatch

import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NativePackPipelineTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun singlePassValidationPreservesFormatAndGlyphChecks() {
        val pack = temp.newFolder("prepared")
        val json = File(pack, "Localize/jp/JP_Example.JSON")
        requireNotNull(json.parentFile).mkdirs()
        File(pack, ".lcpatch-upstream.json").writeText("{}")
        assertThrows(IllegalArgumentException::class.java) { validateNativePack(pack) }
        json.writeText("{\"text\":\"漢字\"}")
        val reads = mutableListOf<File>()
        validateNativePack(pack) { reads.add(it); it.readText() }
        assertEquals(1, reads.count { it == json })
        assertEquals(2, reads.size)
        for (invalid in listOf("{", "[\"\uE000\"]", "[\"\\uE000\"]")) {
            json.writeText(invalid)
            assertThrows(IllegalArgumentException::class.java) { validateNativePack(pack) }
        }
        json.writeText("[]")
        File(pack, ".lcpatch-pua").writeText("1")
        assertThrows(IllegalArgumentException::class.java) { validateNativePack(pack) }
    }

    @Test fun disposableStagingMovesWithoutCopyingThePayload() {
        val storage = LocalPackStorage(temp.newFolder("packs"))
        val stage = temp.newFolder("download")
        val file = File(stage, "example.json").apply { writeText("[]") }
        val original = java.nio.file.Files.createLink(File(temp.root, "original").toPath(), file.toPath())
        val saved = storage.replace(stage, "pack", consumeSource = true)
        assertFalse(stage.exists())
        assertTrue(java.nio.file.Files.isSameFile(original, File(saved, file.name).toPath()))
    }

    @Test fun realJapaneseArchiveAppliesByteForByteToIsolatedLanguageFolder() {
        val archive = System.getenv("LCPATCH_NATIVE_REFERENCE_ZIP")?.let(::File)
        assumeTrue("Optional real Android release fixture", archive?.isFile == true)
        val jp = OverrideLanguage("jp", "日本語", "JP")
        val prepared = temp.newFolder("prepared")
        unpackLocalize(requireNotNull(archive), prepared)
        var reads = 0
        validateNativePack(prepared) { reads++; it.readText() }
        val storage = LocalPackStorage(temp.newFolder("packs"))
        val saved = storage.replace(prepared, "jp", consumeSource = true)
        val raw = File(temp.root, "native-source")
        storage.stage(saved.absolutePath, raw)
        validateNativePack(raw)
        val source = nativeLanguageSource(File(raw, "Localize"), jp)
        val transfer = temp.newFile("transfer.zip")
        runBlocking { zipDirectory(source, transfer.outputStream(), jp) }

        // Exercise the installer directly, not the Stellar binder or a real game's files.
        val localize = temp.newFolder("game", "Localize")
        val target = File(localize, "jp").apply { mkdirs() }
        val untouched = File(target, "unrelated.txt").apply { writeText("original") }
        var applied = 0
        NativeFileInstaller(localize).applyOverlay(transfer.inputStream(), jp.id) { done, _ -> applied = done }
        val prefix = nativeExportPath(jp) + "/"
        ZipFile(archive).use { zip ->
            val entries = zip.entries().asSequence().filter { !it.isDirectory && it.name.startsWith(prefix) &&
                it.name.endsWith(".json", ignoreCase = true) }.toList()
            assertTrue(entries.size > 2000)
            assertEquals(entries.size, applied)
            assertEquals(entries.size, reads)
            for (entry in entries) {
                val output = File(target, entry.name.removePrefix(prefix))
                assertArrayEquals(entry.name, zip.getInputStream(entry).use { it.readBytes() }, output.readBytes())
            }
            println("Native archive: ${entries.size} JSON files, $reads validation reads, $applied installed")
        }
        assertEquals("original", untouched.readText())
    }
}
