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

internal fun SemanticsNodeInteraction.capturePage(name: String) {
    if (InstrumentationRegistry.getArguments().getString("captureNavigation") != "true") return
    val image = captureToImage().asAndroidBitmap()
    val dir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
    File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
}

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

    private fun checkTabSpacing() {
        val tabs = listOf("概觀", "日誌", "設定").map { tab(it).getUnclippedBoundsInRoot() }
        // GlassNavigationBar handles touches on the entire bar, outside the padded semantic slots.
        val centers = tabs.map { (it.left + it.right) / 2 }
        check(tabs.all { it.right - it.left >= 48.dp && it.top == tabs.first().top }) { "Tab alignment: $tabs" }
        check(centers[1] - centers[0] >= 48.dp &&
            (centers[2] - centers[1]) - (centers[1] - centers[0]) in (-2).dp..2.dp) { "Tab spacing: $tabs" }
    }

    // Sample the rendered activity at known Compose frame times. Screenshots cost wall
    // time, so these samples verify motion and ordering, not device frame rate.
    private fun traceMotion(name: String, count: Int, action: () -> Unit) {
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        try {
            ui.onRoot().capturePage("navigation-$name-00")
            action()
            for (step in 1..count) {
                ui.mainClock.advanceTimeBy(48)
                ui.onRoot().capturePage("navigation-$name-${step.toString().padStart(2, '0')}")
            }
        } finally {
            ui.mainClock.autoAdvance = true
        }
        ui.waitForIdle()
        ui.onRoot().capturePage("navigation-$name-end")
    }

    @Test fun motionPressCancelNavigatePopupAndReturn() = withNavigation("floating", blur = true) { activity ->
        val logs = tab("日誌")
        val bounds = logs.getUnclippedBoundsInRoot()
        traceMotion("hold", 5) { logs.performTouchInput { down(center) } }
        tab("概觀").assertIsSelected()
        traceMotion("cancel", 8) { logs.performTouchInput { cancel() } }
        check(bounds == logs.getUnclippedBoundsInRoot())
        tab("概觀").assertIsSelected()
        traceMotion("switch", 12) { logs.performTouchInput { click() } }
        logs.assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsDisplayed()
        traceMotion("open", 8) { ui.onNodeWithContentDescription("更多日誌操作").performClick() }
        ui.onNodeWithText("清除日誌").assertIsDisplayed()
        traceMotion("dismiss", 8) { ui.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() } }
        ui.onNodeWithText("清除日誌").assertDoesNotExist()
        logs.assertIsSelected()
        traceMotion("back", 12) { ui.runOnUiThread { activity.onBackPressedDispatcher.onBackPressed() } }
        tab("概觀").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsNotDisplayed()
    }

    @Test fun glassSwipeClickAndBackStayInSync() = withNavigation("floating", blur = true) { activity ->
        tab("概觀").assertIsSelected()
        checkTabSpacing()
        ui.onRoot().capturePage("navigation")
        ui.onRoot().performTouchInput { swipeLeft() }
        tab("日誌").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-logs")
        val dates = ui.onAllNodes(hasStateDescription("已收合") and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        if (dates.fetchSemanticsNodes().isNotEmpty()) {
            dates[0].performClick()
            val expanded = ui.onNode(hasStateDescription("已展開") and
                SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            expanded.assertIsDisplayed()
            ui.onRoot().capturePage("navigation-expanded")
            expanded.performClick()
        }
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
        // Only popup items are selectable.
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
        ui.onRoot().capturePage("navigation-menu")
        // Repeated keyboard/accessibility activation must not restart the loading state.
        ui.runOnIdle { activate() }
        ui.onNodeWithText("正在讀取漢化包…").assertDoesNotExist()
        ui.onNode(option).assertIsDisplayed().performClick()
        ui.onRoot().capturePage("navigation-download")
        ui.onNodeWithContentDescription("返回").assertIsDisplayed().performClick()
        tab("概觀").assertIsSelected()
    }

    @Test fun libraryAndUpdateChannelReturnWithoutChanges() = withNavigation("floating", blur = true) { activity ->
        ui.onNodeWithText("已下載漢化").performScrollTo().performClick()
        ui.onNodeWithContentDescription("批量刪除漢化包").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-library")
        ui.onNodeWithContentDescription("返回").performClick()
        tab("概觀").assertIsSelected()
        ui.onNodeWithText("漢化詳情").performScrollTo().performClick()
        ui.onNodeWithText("遊戲版本：", substring = true).assertIsDisplayed()
        ui.onRoot().capturePage("navigation-translation")
        ui.onNodeWithText("完成").performScrollTo().performClick()
        tab("設定").performClick()
        ui.onRoot().capturePage("navigation-options")
        ui.onRoot().performTouchInput { swipeUp() }
        ui.onNodeWithText("應用程式更新").performScrollTo().performClick()
        ui.onNodeWithContentDescription("更新渠道").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-update")
        ui.onNodeWithContentDescription("更新渠道").performClick()
        ui.onNode(hasText("正式版") and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).assertIsDisplayed()
        ui.onRoot().capturePage("navigation-channel")
        ui.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithContentDescription("返回").performClick()
        tab("設定").assertIsSelected()
    }

    @Test fun settingsAppearanceAndAboutReturnToSettings() = withNavigation("floating", blur = true) { activity ->
        tab("設定").performTouchInput { click() }
        ui.onNodeWithText("運作模式").assertIsDisplayed()
        ui.onRoot().performTouchInput { swipeUp() }
        ui.onNodeWithText("介面與顯示").performScrollTo().performClick()
        ui.onNodeWithText("底欄樣式").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-display")
        ui.onNodeWithText("底欄樣式").performClick()
        ui.onNodeWithText("標準底欄").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-styles")
        ui.runOnIdle { activity.onBackPressedDispatcher.onBackPressed() }
        ui.onNodeWithText("標準底欄").assertDoesNotExist()
        ui.onNodeWithContentDescription("返回").performClick()
        tab("設定").assertIsSelected()
        ui.onNodeWithText("關於").performScrollTo().assertIsDisplayed()
        if (DiscordEndpoint.availability(activity) == DiscordAvailability.MISSING) {
            ui.onNodeWithText("Discord 豐富狀態").assertIsNotEnabled()
        }
        ui.onRoot().capturePage("navigation-settings")
        ui.onNodeWithText("關於").performClick()
        ui.onNodeWithText("查看原始碼").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-about")
        for ((entry, label) in listOf("開放原始碼與致謝" to "繁簡轉換", "遊戲與運作環境" to "遊戲版本")) {
            ui.onNodeWithText(entry).performScrollTo().performClick()
            ui.onNodeWithText(label).performScrollTo().assertIsDisplayed()
            ui.onNodeWithText("完成").performScrollTo().performClick()
            ui.onNodeWithText("完成").assertDoesNotExist()
        }
        ui.onNodeWithText("裝置資訊").performScrollTo().performClick()
        ui.onNodeWithText("機型").assertIsDisplayed()
        ui.onRoot().capturePage("navigation-device")
        ui.onNodeWithText("完成").performScrollTo().performClick()
        ui.onNodeWithContentDescription("返回").performClick()
        tab("設定").assertIsSelected()
    }

    @Test fun standardWithoutBlurSupportsSwipes() = withNavigation("standard", blur = false) {
        checkTabSpacing()
        ui.onRoot().capturePage("navigation-standard")
        ui.onRoot().performTouchInput { swipeLeft() }
        tab("日誌").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsDisplayed()
        traceMotion("plain", 8) { tab("概觀").performTouchInput { click() } }
        tab("概觀").assertIsSelected()
    }

    @Test fun compatibleFloatingBarSupportsClicks() = withNavigation("floating", blur = true, haze = true) {
        checkTabSpacing()
        ui.onRoot().capturePage("navigation-haze")
        traceMotion("compatible", 8) { tab("日誌").performTouchInput { click() } }
        ui.onNodeWithText("診斷與記錄說明").performClick()
        ui.onNodeWithText("完成").assertIsDisplayed().performClick()
        ui.mainClock.advanceTimeBy(320)
        ui.onNodeWithText("完成").assertDoesNotExist()
        tab("設定").performClick()
        tab("設定").assertIsSelected()
        ui.onNodeWithText("運作模式").assertIsDisplayed()
    }
}
