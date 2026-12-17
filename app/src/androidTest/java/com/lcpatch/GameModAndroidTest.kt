package com.lcpatch

import android.content.Intent
import android.view.accessibility.AccessibilityNodeInfo
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

@RunWith(AndroidJUnit4::class)
class GameModAndroidTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext

    @Test fun bankImportAndRemovalOnDevice() {
        val dir = Files.createTempDirectory(context.cacheDir.toPath(), "test-mods").toFile()
        try {
            val library = GameModStore(File(dir, "library"))
            val name = "Test.assets.bank"
            val audio = "RIFF....FEV ".toByteArray()
            val mod = library.importPc(name, audio.inputStream()).single()
            assertFalse(mod.enabled)
            library.change(mod.id, ModAction.Toggle)
            val overlay = File(dir, "overlay")
            val result = prepareModOverlay(library, "", listOf(MOD_AUDIO + name), overlay, File(dir,"temp")) { error(it) }
            assertEquals(1, result.placed)
            assertArrayEquals(audio, File(overlay, MOD_AUDIO + name).readBytes())
            library.change(mod.id, ModAction.Delete)
            assertTrue(library.list().isEmpty())
        } finally { dir.deleteRecursively() }
    }

    private fun node(text: String): AccessibilityNodeInfo {
        val end = SystemClock.elapsedRealtime() + 12000
        while (SystemClock.elapsedRealtime() < end) {
            val nodes = instrumentation.uiAutomation.rootInActiveWindow?.findAccessibilityNodeInfosByText(text)
            nodes?.firstOrNull { it.text?.toString() == text && it.isVisibleToUser }?.let { return it }
            SystemClock.sleep(150)
        }
        error("沒有找到 $text")
    }

    @Test fun rootBottomNavigationOpensLibraryAndFourthTab() {
        val prefs = context.getSharedPreferences("translations", 0)
        val state = context.getSharedPreferences("app_state", 0)
        val prevRoot = prefs.getBoolean("root_mode", false)
        val prevSetup = state.getBoolean("onboarding_done", false)
        val prevPrompts = state.getBoolean("show_update_prompts", true)
        prefs.edit().putBoolean("root_mode", true).commit()
        state.edit().putBoolean("onboarding_done", true).putBoolean("show_update_prompts", false).commit()
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            fun click(label: String) {
                var n = node(label)
                while (!n.isClickable && n.parent != null) n = n.parent
                assertTrue(n.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                SystemClock.sleep(800)
            }
            click("模組")
            node("匯入 PC 模組")
            click("設定")
            node("運作模式")
        } finally {
            activity.finish()
            instrumentation.waitForIdleSync()
            prefs.edit().putBoolean("root_mode", prevRoot).commit()
            state.edit().putBoolean("onboarding_done", prevSetup).putBoolean("show_update_prompts", prevPrompts).commit()
        }
    }
}
