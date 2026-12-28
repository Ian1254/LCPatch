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
            val audio = "RIFF\u0014\u0000\u0000\u0000FEV FMT \b\u0000\u0000\u000012345678".toByteArray()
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

    @Test fun modeSwitchPreservesBothOverlaysOnAndroid() {
        val dir = Files.createTempDirectory(context.cacheDir.toPath(), "mode switch").toFile()
        try {
            val pack = File(dir, "Localize/cn/JP_UI.json")
            val sound = File(dir, "LCPatchMods/test.bank")
            listOf(pack, sound).forEach { it.parentFile!!.mkdirs(); it.writeText(it.name) }
            fun switch(root: Boolean): Int {
                val script = ModeSwitch(root, true, true).command(dir.absolutePath, "true")
                val child = ProcessBuilder("/system/bin/sh", "-c", script).redirectErrorStream(true).start()
                child.inputStream.bufferedReader().use { it.readText() }
                return child.waitFor()
            }
            repeat(3) {
                assertEquals(0, switch(false))
                assertFalse(pack.exists() || sound.exists())
                assertEquals(0, switch(true))
                assertEquals(pack.name, pack.readText())
                assertEquals(sound.name, sound.readText())
            }
            val collision = File(dir, "LCPatchMods.mode-paused")
            collision.writeText("keep")
            assertNotEquals(0, switch(false))
            assertEquals("keep", collision.readText())
            assertTrue(pack.exists() && sound.exists())
        } finally { dir.deleteRecursively() }
    }

    private fun node(text: String, clickable: Boolean = false): AccessibilityNodeInfo {
        val end = SystemClock.elapsedRealtime() + 20000
        val seen = linkedSetOf<String>()
        fun find(n: AccessibilityNodeInfo): AccessibilityNodeInfo? {
            if (!n.refresh()) return null
            for (value in listOfNotNull(n.contentDescription, n.text)) {
                val label = value.toString().trim()
                if (label.isEmpty()) continue
                seen.add(label.take(40))
                if (label == text || label.lines().any { it.trim() == text } || label.startsWith("$text,")) {
                    if (!clickable) return n
                    var candidate: AccessibilityNodeInfo? = n
                    while (candidate != null) {
                        if (candidate.isClickable) return candidate
                        candidate = candidate.parent
                    }
                }
            }
            for (i in 0 until n.childCount) {
                val child = n.getChild(i) ?: continue
                find(child)?.let { return it }
            }
            return null
        }
        val automation = instrumentation.uiAutomation
        while (SystemClock.elapsedRealtime() < end) {
            val root = automation.rootInActiveWindow
            if (root != null) find(root)?.let { return it }
            SystemClock.sleep(250)
        }
        error("沒有找到 $text，畫面元件為 $seen")
    }

    @Test fun rootBottomNavigationOpensLibraryAndFourthTab() {
        val prefs = context.getSharedPreferences("translations", 0)
        val state = context.getSharedPreferences("app_state", 0)
        val prevRoot = prefs.getBoolean("root_mode", false)
        val prevMods = state.getBoolean("mods_enabled", false)
        val prevSetup = state.getBoolean("onboarding_done", false)
        val prevPrompts = state.getBoolean("show_update_prompts", true)
        prefs.edit().putBoolean("root_mode", true).commit()
        state.edit().remove("mods_enabled").putBoolean("onboarding_done", true).putBoolean("show_update_prompts", false).commit()
        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        try {
            fun click(label: String) {
                val n = node(label, clickable = true)
                assertTrue(n.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                SystemClock.sleep(800)
            }
            click("設定")
            click("遊戲模組")
            assertTrue(state.getBoolean("mods_enabled", false))
            click("模組")
            node("匯入 PC 模組")
            click("設定")
            click("遊戲模組")
            assertFalse(state.getBoolean("mods_enabled", true))
            node("運作模式")
            // The previous fourth tab must be gone before the next action.
            val tabs = mutableSetOf<String>()
            fun collect(n: AccessibilityNodeInfo, tabParent: Boolean = false) {
                if (!n.refresh()) return
                // Android may omit ACTION_CLICK for the already selected Role.Tab.
                val tabCandidate = n.isSelected || n.isClickable || tabParent
                if (tabCandidate) {
                    for (value in listOfNotNull(n.contentDescription, n.text)) {
                        value.lines().map { it.substringBefore(',').trim() }
                            .filterTo(tabs) { it in listOf("概觀", "模組", "日誌", "設定") }
                    }
                }
                for (i in 0 until n.childCount) n.getChild(i)?.let { collect(it, tabCandidate) }
            }
            val deadline = SystemClock.elapsedRealtime() + 5000
            do {
                tabs.clear()
                instrumentation.uiAutomation.rootInActiveWindow?.let { collect(it) }
                if (tabs == setOf("概觀", "日誌", "設定")) break
                SystemClock.sleep(200)
            } while (SystemClock.elapsedRealtime() < deadline)
            assertTrue("底欄缺少原有分頁：$tabs", tabs.containsAll(listOf("概觀", "日誌", "設定")))
            assertFalse("停用後仍有模組分頁：$tabs", "模組" in tabs)
            click("日誌")
            click("設定")
            node("遊戲模組")
        } finally {
            activity.finish()
            instrumentation.waitForIdleSync()
            prefs.edit().putBoolean("root_mode", prevRoot).commit()
            state.edit().putBoolean("mods_enabled", prevMods).putBoolean("onboarding_done", prevSetup).putBoolean("show_update_prompts", prevPrompts).commit()
        }
    }
}
