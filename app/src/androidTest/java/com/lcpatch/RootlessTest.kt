package com.lcpatch

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class RootlessTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun unknownLegacyModeDoesNotEnableRoot() {
        val prefs = context.getSharedPreferences("translations", Context.MODE_PRIVATE)
        prefs.edit().putString("patch_mode", "retired").putBoolean("root_mode", true).commit()
        assertFalse(TranslationRepository(context).rootMode())
        assertFalse(prefs.contains("patch_mode"))
        assertFalse(TranslationRepository(context).rootMode())
    }

    @Test fun nativeChoiceFollowsSelectedLanguageAcrossRestarts() {
        val prefs = context.getSharedPreferences("translations", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("root_mode", false).putString("override_language", "jp")
            .putString("native_active_language", "jp").putString("native_active_name", "Japanese")
            .putString("native_active_version", "123").putString("native_active_source_path", "/test/jp").commit()
        val repository = TranslationRepository(context)
        assertEquals("Japanese", repository.activeName())
        repository.setTargetLanguage(OverrideLanguage("kr", "한국어", "KR"))
        assertFalse(repository.translationEnabled())
        assertNull(repository.activePackPath())
        assertNull(repository.activeVersion())
        repository.setTargetLanguage(OverrideLanguage("jp", "日本語", "JP"))
        val reopened = TranslationRepository(context)
        assertEquals("/test/jp", reopened.activePackPath())
        assertEquals("123", reopened.activeVersion())
        assertTrue(reopened.translationEnabled())
        prefs.edit().remove("native_active_jp_name").remove("native_active_jp_version")
            .remove("native_active_jp_source_path").commit()
    }

    @Test fun missingStellarReleasesTheTaskAndRecordsFailure() {
        if (NativeStorageClient.managerInstalled(context)) return
        val revision = BackgroundApplyState.state.value.revision
        val activity = InstrumentationRegistry.getInstrumentation().startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        try {
            activity.runOnUiThread { TranslationApplyService.start(context, "test-pack", launchGame = true) }
            val limit = SystemClock.elapsedRealtime() + 10000
            while (BackgroundApplyState.state.value.revision == revision &&
                SystemClock.elapsedRealtime() < limit) SystemClock.sleep(100)
            val result = BackgroundApplyState.state.value
            assertTrue(result.failed && !result.busy)
            assertTrue(result.result.orEmpty().contains("Stellar"))
            assertNull(result.launchRequest)
            assertTrue(LogRepository(context).read().any { it.code == "translation.background_apply_failed" })
        } finally { activity.finish() }
    }

    @Test fun automaticApplyWaitsForResourceReplacement() {
        val dir = Files.createTempDirectory(context.cacheDir.toPath(), "refresh").toFile()
        try {
            val original = File(dir, "jp/JP_Example.json").apply { parentFile.mkdirs(); writeText("old") }
            val archive = ByteArrayOutputStream().also { out ->
                ZipOutputStream(out).use { zip ->
                    zip.putNextEntry(ZipEntry("JP_Example.json"))
                    zip.write("translated".toByteArray())
                    zip.closeEntry()
                }
            }.toByteArray()
            val start = SystemClock.elapsedRealtime()
            var launched = 0L
            NativeFileInstaller(dir).applyOverlay(archive.inputStream(), "jp", launch = {
                launched = SystemClock.elapsedRealtime()
                assertEquals("old", original.readText())
                original.writeText("updated")
                true
            })
            val finish = SystemClock.elapsedRealtime()
            android.util.Log.i("TestRunner", "Prepared in ${launched-start} ms, refresh and apply in ${finish-launched} ms")
            assertEquals("translated", original.readText())
        } finally { dir.deleteRecursively() }
    }

    @Test fun repeatOverlayPreservesIdenticalFilesAndRepairsChangedContent() {
        val dir = Files.createTempDirectory(context.cacheDir.toPath(), "overlay").toFile()
        try {
            val language = File(dir, "jp").apply { mkdirs() }
            val first = File(language, "JP_0.json").apply { writeText("old") }
            val archive = ByteArrayOutputStream().also { out ->
                ZipOutputStream(out).use { zip ->
                    repeat(100) { i ->
                        zip.putNextEntry(ZipEntry("JP_$i.json"))
                        zip.write("{\"id\":$i}".toByteArray())
                        zip.closeEntry()
                    }
                }
            }.toByteArray()
            val installer = NativeFileInstaller(dir)
            repeat(3) { round ->
                if (round == 1) {
                    assertTrue(first.setLastModified(1600000000000L))
                    File(language, "JP_1.json").writeText("{\"id\":2}")
                }
                val start = SystemClock.elapsedRealtime()
                installer.applyOverlay(archive.inputStream(), "jp")
                android.util.Log.i("TestRunner", "Overlay $round: ${SystemClock.elapsedRealtime() - start} ms")
                if (round > 0) assertEquals(1600000000000L, first.lastModified())
                repeat(100) { i -> assertEquals("{\"id\":$i}", File(language, "JP_$i.json").readText()) }
            }
        } finally { dir.deleteRecursively() }
    }
}
