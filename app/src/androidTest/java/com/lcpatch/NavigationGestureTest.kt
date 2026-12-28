package com.lcpatch

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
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

    @Test fun glassSwipeClickAndBackStayInSync() = withNavigation("floating", blur = true) { activity ->
        ui.onNodeWithContentDescription("概觀").assertIsSelected()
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

    @Test fun standardWithoutBlurSupportsSwipes() = withNavigation("standard", blur = false) {
        ui.onRoot().performTouchInput { swipeLeft() }
        tab("日誌").assertIsSelected()
        ui.onNodeWithText("診斷與記錄說明").assertIsDisplayed()
    }

    @Test fun compatibleFloatingBarSupportsClicks() = withNavigation("floating", blur = true, haze = true) {
        tab("設定").performClick()
        tab("設定").assertIsSelected()
        ui.onNodeWithText("運作模式").assertIsDisplayed()
    }
}
