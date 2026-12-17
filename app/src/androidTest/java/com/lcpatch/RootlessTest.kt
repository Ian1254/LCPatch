package com.lcpatch

import android.app.NotificationManager
import android.content.Context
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

    @Test fun notificationTargetsPrivateServiceWithoutOpeningActivity() {
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            TranslationApplyService.prepare(context, "test-pack")
            val deadline = SystemClock.elapsedRealtime() + 5000
            while (manager.activeNotifications.none { it.id == 12403 } &&
                SystemClock.elapsedRealtime() < deadline) SystemClock.sleep(100)
            val action = manager.activeNotifications.single { it.id == 12403 }.notification.contentIntent
            assertFalse(action.isActivity)
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                assertTrue(action.isImmutable)
                assertTrue(action.isForegroundService)
            }
            val component = android.content.ComponentName(context, TranslationApplyService::class.java)
            assertFalse(context.packageManager.getServiceInfo(component, 0).exported)
        } finally {
            TranslationApplyService.cancelPreparation(context)
        }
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
