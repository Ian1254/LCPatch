package com.lcpatch

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Scaffold
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class ActionMotionTest {
    @get:Rule val ui = createComposeRule()

    @Test fun logDaysStartCollapsedAndToggleIndependently() {
        val events = listOf(LogEvent("2026-11-13T12:00:00Z", "INFO", "done", "完成下載", ""),
            LogEvent("2026-11-12T12:00:00Z", "ERROR", "failed", "套用失敗", ""))
        val days = groupLogEventsByDate(events, java.time.ZoneId.systemDefault())
        val expanded = mutableStateOf(emptyList<String>())
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                LazyColumn { logPage(events, expanded.value) { day ->
                    expanded.value = if (day in expanded.value) expanded.value - day else expanded.value + day
                } }
            }
        }
        events.forEach { ui.onNodeWithText(it.message).assertDoesNotExist() }
        ui.onNodeWithText(days.first().label).performClick()
        ui.onNodeWithText("完成下載").assertIsDisplayed()
        ui.onNodeWithText("套用失敗").assertDoesNotExist()
        ui.onNodeWithText(days.last().label).performClick()
        ui.onNodeWithText(days.first().label).performClick()
        ui.onNodeWithText("完成下載").assertDoesNotExist()
        ui.onNodeWithText("套用失敗").assertIsDisplayed()
    }

    @Test fun appearanceChoicesKeepSettingsValuesAndSingleSelection() {
        val mode = mutableStateOf("system")
        val bar = mutableStateOf("floating")
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                SystemCard { AppearanceOptions(mode.value, { mode.value = it }, bar.value, { bar.value = it }) }
            }
        }
        ui.onNodeWithText("跟隨系統").assertIsSelected()
        ui.onNodeWithText("深色").performClick().assertIsSelected()
        ui.onNodeWithText("跟隨系統").assertIsNotSelected()
        ui.onNodeWithText("標準底欄").performClick().assertIsSelected()
        ui.onNodeWithText("懸浮底欄").assertIsNotSelected()
        ui.runOnIdle { assertEquals("dark", mode.value); assertEquals("standard", bar.value) }
    }

    @Test fun toolbarActionsHaveEqualBoundsAndBatchSelectionUsesWholeCard() {
        val checked = mutableStateOf(false)
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                Column {
                    SystemInnerTopBar("1 項", {}) { SystemPackDeleteActions(true, false, true, false, false, {}, {}, {}) }
                    SystemDownloadedPackCard("測試漢化", "123", false, checked.value, batchMode = true,
                        onToggle = { checked.value = !checked.value })
                }
            }
        }
        val back = ui.onNodeWithContentDescription("返回").getUnclippedBoundsInRoot()
        val delete = ui.onNodeWithContentDescription("刪除已選漢化包").assertIsNotEnabled().getUnclippedBoundsInRoot()
        check(back.right - back.left == delete.right - delete.left && back.top == delete.top &&
            back.bottom == delete.bottom && back.bottom - back.top >= 47.dp) {
            "Uneven toolbar: $back / $delete"
        }
        ui.onNodeWithContentDescription("選取 測試漢化").assertIsOff().performClick().assertIsOn()
    }

    @Test fun openPackMenuReplacesLoadingRowWithoutReopening() {
        val loading = mutableStateOf(true)
        val open = mutableStateOf(true)
        var downloads = 0
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                Scaffold { _ ->
                    Box(Modifier.size(200.dp, 56.dp)) {
                        SystemPackMenu(open.value, emptyList(), loading.value, null, "尚未選擇", null,
                            { open.value = false }, { downloads++ }, {})
                    }
                }
            }
        }
        ui.mainClock.advanceTimeBy(240)
        ui.onNodeWithText("正在讀取漢化包…").assertIsDisplayed().assertIsNotEnabled()
        ui.runOnIdle { loading.value = false }
        ui.onNodeWithText("正在讀取漢化包…").assertDoesNotExist()
        ui.onNodeWithText("下載漢化").assertIsDisplayed().performClick()
        ui.onNodeWithText("下載漢化").assertDoesNotExist()
        ui.runOnIdle { assertEquals(1, downloads) }

        // Closing during the next load must not flash the previous results.
        ui.runOnIdle { loading.value = true; open.value = true }
        ui.mainClock.advanceTimeBy(240)
        ui.onNodeWithText("正在讀取漢化包…").assertIsDisplayed()
        ui.mainClock.autoAdvance = false
        try {
            ui.runOnIdle { open.value = false; loading.value = false }
            ui.mainClock.advanceTimeBy(48)
            ui.onNodeWithText("下載漢化").assertDoesNotExist()
        } finally { ui.mainClock.autoAdvance = true }
        ui.onNodeWithText("正在讀取漢化包…").assertDoesNotExist()

        // A fast local read must skip the placeholder entirely.
        ui.mainClock.autoAdvance = false
        try {
            ui.runOnIdle { loading.value = true; open.value = true }
            ui.mainClock.advanceTimeBy(96)
            ui.onNodeWithText("正在讀取漢化包…").assertDoesNotExist()
            ui.runOnIdle { loading.value = false }
        } finally { ui.mainClock.autoAdvance = true }
        ui.onNodeWithText("下載漢化").assertIsDisplayed()
    }

    @Test fun switchRowHasOneNamedStateAndOneAccessibleAction() {
        val checked = mutableStateOf(false)
        var changes = 0
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                SystemSwitchPreference("背景模糊", summary = "測試說明", checked = checked.value) {
                    changes++
                    checked.value = it
                }
            }
        }
        ui.onAllNodes(isToggleable()).assertCountEquals(1)
        ui.onNodeWithText("背景模糊").assertIsOff().performSemanticsAction(SemanticsActions.OnClick)
        ui.onNodeWithText("測試說明").assertIsOn()
        ui.runOnIdle { assertEquals(1, changes) }
    }

    @Test fun cancelWinsEvenWhenConfirmArrivesDuringExit() {
        val results = mutableListOf<String>()
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                SystemConfirmDialog("確認動作", "範例", "確認", { results.add("cancel") }, { results.add("confirm") })
            }
        }
        fun click(label: String) = checkNotNull(ui.onNodeWithText(label).fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        val cancel = click("取消")
        val confirm = click("確認")
        ui.runOnIdle { cancel(); confirm(); cancel() }
        ui.runOnIdle { assertEquals(listOf("cancel"), results) }
    }

    @Test fun progressSemanticsAndClicksDoNotWaitForPaint() {
        val progress = mutableStateOf<Float?>(.2f)
        var clicks = 0
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                Column {
                    SystemProgressActionButton("下載", progress.value, busy = progress.value != null) { clicks++ }
                    SystemTextButton("返回", { clicks++ })
                }
            }
        }
        val action = ui.onNodeWithText("下載")
        action.assertIsNotEnabled()
        val bounds = action.getUnclippedBoundsInRoot()
        ui.mainClock.autoAdvance = false
        ui.runOnIdle { progress.value = .8f }
        ui.mainClock.advanceTimeBy(32)
        action.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo,
            ProgressBarRangeInfo(.8f, 0f..1f)))
        ui.onNodeWithText("返回").performClick()
        ui.runOnIdle { assertEquals(1, clicks); progress.value = null }
        ui.mainClock.advanceTimeByFrame()
        action.assertIsEnabled().performClick()
        ui.runOnIdle { assertEquals(2, clicks) }
        assertEquals(bounds, action.getUnclippedBoundsInRoot())
    }

    @Test fun stageResetAndCompletionNeverShowStaleFill() {
        val progress = mutableStateOf(.8f)
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "dark") {
                SystemProgressActionButton("下載", progress.value, busy = true) {}
            }
        }
        val action = ui.onNodeWithText("下載")
        // Sample the center line away from the label and rounded corners.
        fun sample() = action.captureToImage().toPixelMap().run { this[width / 4, height / 2] }
        val filled = sample()
        ui.mainClock.autoAdvance = false
        ui.runOnIdle { progress.value = .1f }
        ui.mainClock.advanceTimeByFrame()
        assertNotEquals(filled, sample())
        ui.runOnIdle { progress.value = 1f }
        ui.mainClock.advanceTimeByFrame()
        assertEquals(filled, sample())
    }
}
