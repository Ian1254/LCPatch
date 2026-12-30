package com.lcpatch

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Rule
import org.junit.Test

class NavigationGestureTest {
    @get:Rule val ui = createEmptyComposeRule()

    private fun tab(label: String) = ui.onNode(
        SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and
            (hasContentDescription(label) or hasText(label))
    )

    private fun withNavigation(style: String, blur: Boolean, haze: Boolean = false, test: (MainActivity) -> Unit) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("app_state", 0)
        val values = mapOf("onboarding_done" to true, "show_update_prompts" to false,
            "mods_enabled" to false, "blur_enabled" to blur, "haze_renderer_enabled" to haze)
        val saved = prefs.all
        try {
            prefs.edit().apply { values.forEach { (key, value) -> putBoolean(key, value) } }
                .putString("navigation_style", style).commit()
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var activity: MainActivity
                scenario.onActivity { activity = it }
                test(activity)
            }
        } finally {
            prefs.edit().apply {
                values.keys.forEach { key ->
                    if (key in saved) putBoolean(key, saved[key] as Boolean) else remove(key)
                }
                putString("navigation_style", saved["navigation_style"] as String?)
            }.commit()
        }
    }

    private fun capture(activity: MainActivity, name: String) {
        if (InstrumentationRegistry.getArguments().getString("captureNavigation") == "true") {
            val image = ui.onRoot().captureToImage().asAndroidBitmap()
            File(activity.cacheDir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun checkTabSpacing() {
        val tabs = listOf("概觀", "日誌", "設定").map { tab(it).getUnclippedBoundsInRoot() }
        check(tabs.all { it.right - it.left >= 48.dp && it.bottom - it.top >= 48.dp }) { "Small tab: $tabs" }
        check(tabs.zipWithNext().all { (a, b) -> b.left - a.right in 7.dp..9.dp && a.top == b.top }) { "Tab spacing: $tabs" }
    }

    @Test fun glassSwipeClickAndBackStayInSync() = withNavigation("floating", blur = true) { activity ->
        tab("概觀").assertIsSelected()
        checkTabSpacing()
        capture(activity, "navigation")
        ui.onRoot().performTouchInput { swipeLeft() }
        tab("日誌").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsDisplayed()
        tab("設定").performClick()
        ui.onNodeWithText("運作模式").assertIsDisplayed()
        ui.onRoot().performTouchInput { swipeRight() }
        tab("日誌").assertIsSelected()
        ui.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
        tab("概觀").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsNotDisplayed()
    }

    @Test fun backDuringOverviewSwipeCancelsPaging() = withNavigation("floating", blur = true) { activity ->
        checkBackDuringDrag(activity, returnToEdge = false)
        checkBackDuringDrag(activity, returnToEdge = true)
    }

    private fun checkBackDuringDrag(activity: MainActivity, returnToEdge: Boolean) {
        tab("概觀").assertIsSelected()
        ui.mainClock.autoAdvance = false
        try {
            ui.onRoot().performTouchInput {
                down(percentOffset(.85f, .5f))
                moveTo(percentOffset(.55f, .5f), 80)
                moveTo(percentOffset(.2f, .5f), 80)
                if (returnToEdge) moveTo(percentOffset(.95f, .5f), 80)
            }
            ui.mainClock.advanceTimeBy(64)
            ui.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() }
            ui.mainClock.advanceTimeBy(32)
            ui.onRoot().performTouchInput {
                if (returnToEdge) moveTo(percentOffset(.15f, .5f), 80)
                up()
            }
        } finally { ui.mainClock.autoAdvance = true }
        tab("概觀").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsNotDisplayed()
    }

    @Test fun submenuBackAndClearCancellationPreserveLogsPage() = withNavigation("floating", blur = true) { activity ->
        tab("日誌").performClick()
        ui.onNodeWithContentDescription("更多日誌操作").performClick()
        ui.onNodeWithText("匯出診斷文件").performClick()
        ui.onNodeWithText("分享診斷文件").assertIsDisplayed()
        ui.onNodeWithText("儲存診斷文件").assertIsDisplayed()
        ui.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("分享診斷文件").assertDoesNotExist()
        ui.onNodeWithText("清除日誌").assertIsDisplayed().performClick()
        ui.onNodeWithText("取消").performClick()
        ui.onNodeWithText("確認清除").assertDoesNotExist()
        tab("日誌").assertIsSelected()
    }

    @Test fun packDropdownAndInnerPageBackReturnToOverview() = withNavigation("floating", blur = true) { activity ->
        val trigger = ui.onNodeWithText("選擇漢化包").assertIsEnabled()
        val anchor = trigger.getUnclippedBoundsInRoot()
        val activate = checkNotNull(trigger.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        trigger.performClick()
        // The background shortcut may be off-screen. Only popup items are selectable.
        val option = hasText("下載漢化") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)
        try {
            ui.waitUntil(6000) { ui.onAllNodes(option).fetchSemanticsNodes().isNotEmpty() }
        } catch (timeout: ComposeTimeoutException) {
            throw AssertionError("Missing download menu item: ${ui.onRoot().printToString()}", timeout)
        }
        ui.onNode(option).assertIsDisplayed()
        val row = ui.onNode(option).getUnclippedBoundsInRoot()
        check(row.top - anchor.bottom in 0.dp..24.dp && row.left - anchor.left in (-1).dp..12.dp) {
            "Pack menu not below start: $anchor -> $row"
        }
        capture(activity, "navigation-menu")
        // Repeated keyboard/accessibility activation must not restart the loading state.
        ui.runOnIdle { activate() }
        ui.onNodeWithText("正在讀取漢化包…").assertDoesNotExist()
        ui.onNode(option).assertIsDisplayed().performClick()
        capture(activity, "navigation-download")
        ui.onNodeWithContentDescription("返回").assertIsDisplayed().performClick()
        tab("概觀").assertIsSelected()
    }

    @Test fun standardWithoutBlurSupportsSwipes() = withNavigation("standard", blur = false) {
        checkTabSpacing()
        ui.onRoot().performTouchInput { swipeLeft() }
        tab("日誌").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsDisplayed()
    }

    @Test fun compatibleFloatingBarSupportsClicks() = withNavigation("floating", blur = true, haze = true) {
        checkTabSpacing()
        tab("日誌").performClick()
        ui.onNodeWithText("診斷與記錄說明").performClick()
        ui.onNodeWithText("完成").assertIsDisplayed().performClick()
        ui.mainClock.advanceTimeBy(320)
        ui.onNodeWithText("完成").assertDoesNotExist()
        tab("設定").performClick()
        tab("設定").assertIsSelected()
        ui.onNodeWithText("運作模式").assertIsDisplayed()
    }
}
