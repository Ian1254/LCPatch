package com.lcpatch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.CompositionLocalProvider
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import top.yukonga.miuix.kmp.theme.MiuixTheme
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

    @Test fun actionsAndLogTextHaveContrastInBothThemes() {
        fun checkContrast(label: String, ink: Color, surface: Color) {
            val a = ink.compositeOver(surface).luminance()
            val b = surface.luminance()
            val ratio = (maxOf(a, b) + .05f) / (minOf(a, b) + .05f)
            check(ratio >= 4.5f) { "$label contrast $ratio" }
        }
        val mode = mutableStateOf("light")
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, mode.value) {
                val colors = MiuixTheme.colorScheme
                val palette = systemSurfacePalette()
                checkContrast("${mode.value} primary", Color.White, ActionFill)
                checkContrast("${mode.value} text action", palette.actionInk, colors.surfaceContainer)
                checkContrast("${mode.value} log entry", colors.onSurface, colors.surface)
                checkContrast("${mode.value} log time", SecondaryInk, colors.surface)
                checkContrast("${mode.value} disabled explanation", SecondaryInk, colors.surfaceContainer)
            }
        }
        ui.runOnIdle { mode.value = "dark" }
        ui.waitForIdle()
    }

    @Test fun moduleSlotMovesExistingTabsWithoutChangingTheSelectedPage() {
        val reveal = mutableStateOf(0f)
        val floating = mutableStateOf(true)
        var tapped = -1
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "dark") {
                SystemBottomNavigation(3, listOf("概觀", "模組", "日誌", "設定"),
                    listOf(AppSymbols.Home, AppSymbols.Mods, AppSymbols.Logs, AppSymbols.Settings),
                    floating = floating.value, moduleReveal = reveal.value) { tapped = it }
            }
        }
        fun logsAt(fraction: Float): Float {
            ui.runOnIdle { reveal.value = fraction }
            ui.onNodeWithText("設定").assertIsSelected()
            val bounds = ui.onNodeWithText("日誌").getUnclippedBoundsInRoot()
            return (bounds.left.value + bounds.right.value) / 2f
        }
        for (style in listOf(true, false)) {
            ui.runOnIdle { floating.value = style }
            val start = logsAt(0f)
            val mid = logsAt(.5f)
            val end = logsAt(1f)
            check(start < mid && mid < end)
            assertEquals(mid, logsAt(.5f), .5f)
            ui.onNodeWithText("日誌").performClick()
            ui.runOnIdle { assertEquals(2, tapped); tapped = -1 }
            assertEquals(start, logsAt(0f), .5f)
        }
    }

    @Test fun pressingATabAndCancellingRestoresItsAppearanceWithoutNavigating() {
        val selection = mutableStateOf(0)
        lateinit var keyboard: () -> Unit
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                val manager = LocalInputModeManager.current
                keyboard = { manager.requestInputMode(InputMode.Keyboard) }
                SystemBottomNavigation(selection.value, listOf("概觀", "日誌", "設定"),
                    listOf(AppSymbols.Home, AppSymbols.Logs, AppSymbols.Settings), floating = true) { selection.value = it }
            }
        }
        val tab = ui.onNodeWithContentDescription("日誌")
        fun background() = tab.captureToImage().toPixelMap().run { this[width / 6, height / 2] }
        val initial = background()
        val bounds = tab.getUnclippedBoundsInRoot()
        tab.performTouchInput { down(center) }
        ui.mainClock.advanceTimeBy(240)
        assertNotEquals(initial, background())
        tab.performTouchInput { cancel() }
        ui.mainClock.advanceTimeBy(320)
        assertEquals(bounds, tab.getUnclippedBoundsInRoot())
        assertEquals(initial, background())
        tab.assertIsNotSelected()
        ui.runOnIdle { keyboard() }
        tab.performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        tab.performKeyInput { pressKey(Key.Enter) }.assertIsSelected()
    }

    @Test fun populatedPackMenuKeepsNamesAndSelectionSeparate() {
        val packs = listOf(DownloadedTranslation("OurPlay 神人漢化", "ourplay", version = "189"),
            DownloadedTranslation("零協會漢化", "llc", version = "2026111901"))
        val open = mutableStateOf(false)
        var applied: DownloadedTranslation? = null
        val state = OverviewUiState(packs[0].name, "繁體", "日本語", true, false, true, "1", false,
            "", "", "", true, true, 1, "", packs[0].version)
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "dark") {
                Scaffold { _ ->
                    SystemTranslationPanel(state, {}, {}, {}, onChoosePack = { open.value = true }, packMenu = {
                        SystemPackMenu(open.value, packs, false, packs[0].path, state.name, state.packVersion,
                            { open.value = false }, {}, { applied = it })
                    })
                }
            }
        }
        val trigger = ui.onNodeWithText(packs[0].name)
        val bounds = trigger.getUnclippedBoundsInRoot()
        trigger.performClick()
        val first = ui.onNode(hasText(packs[0].name) and isSelected()).assertIsDisplayed().getUnclippedBoundsInRoot()
        val second = ui.onNodeWithText(packs[1].name).assertIsDisplayed().assertIsNotSelected()
        check(first.top >= bounds.bottom && second.getUnclippedBoundsInRoot().top >= first.bottom)
        second.performClick()
        ui.runOnIdle { assertEquals(packs[1], applied) }
    }

    @Test fun singlePackStaysAnchoredDuringDrag() {
        val pack = DownloadedTranslation("零協會漢化", "llc", version = "2026122501")
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "dark") {
                Scaffold { _ ->
                    Box(Modifier.size(220.dp, 64.dp)) {
                        SystemPackMenu(true, listOf(pack), false, pack.path, pack.name, pack.version, {}, {}, {})
                    }
                }
            }
        }
        val row = ui.onNode(hasText(pack.name) and isSelected()).assertIsDisplayed()
        val initial = row.getUnclippedBoundsInRoot()
        row.performTouchInput { down(center); moveTo(center.copy(y = center.y + height * .8f), 120) }
        try {
            ui.mainClock.advanceTimeBy(64)
            assertEquals(initial, row.assertIsDisplayed().getUnclippedBoundsInRoot())
        } finally { row.performTouchInput { cancel() } }
    }

    @Test fun overviewDistinguishesReadErrorFromEmptyLibraryAndMissingSelection() {
        val status = mutableStateOf(LibraryStatus.Failed)
        val state = OverviewUiState("尚未選擇", "", "日本語", false, false, true, "1.0", false,
            "尚未連接", "未檢查", "服務狀態：未安裝 Stellar", false, false, 0, "")
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                Column {
                    SystemQuickActions(null, {}, 0, status.value)
                    SystemEnvironmentPanel(state, {}, {}, {}, "授權／檢查 Stellar")
                }
            }
        }
        ui.onNodeWithText("無法讀取").assertIsDisplayed()
        ui.onNodeWithText("0 個").assertDoesNotExist()
        ui.onNodeWithText("未安裝").assertIsDisplayed()
        ui.onNodeWithText("未授權").assertDoesNotExist()
        ui.onRoot().capturePage("navigation-read-error")
        ui.runOnIdle { status.value = LibraryStatus.Ready }
        ui.onNodeWithText("0 個").assertIsDisplayed()
        ui.onNodeWithText("漢化詳情").performClick()
        ui.onNodeWithText("尚未選擇漢化包").assertIsDisplayed()
    }

    @Test fun networkFailureKeepsOriginalMessageInDetails() {
        val raw = "Unable to resolve host \"api.github.com\": No address associated with hostname"
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                SystemLogEntry(LogEvent("2026-11-13T12:00:00Z", "ERROR", "failed", raw, ""))
            }
        }
        ui.onNodeWithText(raw).assertDoesNotExist()
        ui.onNodeWithText("無法解析主機名稱", substring = true).assertIsDisplayed().performClick()
        ui.onNodeWithText(raw).assertIsDisplayed()
    }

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

    @Test fun logButtonFloatsOnlyWhenContentScrollsUnderIt() {
        val list = LazyListState()
        val theme = mutableStateOf("light")
        val events = List(20) { LogEvent("2026-11-13T12:00:00Z", "INFO", "done", "完成下載 ${20 - it}", "") }
        val day = groupLogEventsByDate(events, java.time.ZoneId.systemDefault()).single().label
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, theme.value) {
                val layer = rememberBarBackdrop()
                val anchor = rememberGlassPopupAnchor()
                CompositionLocalProvider(LocalPageChrome provides PageChrome(layer, null)) {
                    SystemCanvas {
                        LazyColumn(Modifier.fillMaxSize().then(if (layer == null) Modifier else Modifier.layerBackdrop(layer))
                            .background(MiuixTheme.colorScheme.surface), state = list,
                            contentPadding = PaddingValues(start = PageGap, top = 92.dp, end = PageGap)) {
                            logPage(events, listOf(day)) {}
                        }
                        TopLevelProgressiveBar(layer, pageTitles = listOf("日誌"), pagePosition = 0f,
                            scrolled = list.canScrollBackward) { LogMenuButton(anchor, false, false) {} }
                    }
                }
            }
        }
        val button = ui.onNodeWithContentDescription("更多日誌操作")
        val bounds = button.getUnclippedBoundsInRoot()
        for (mode in listOf("light", "dark")) {
            ui.runOnIdle { theme.value = mode }
            for (enter in listOf(true, false)) {
                val name = "navigation-$mode-" + if (enter) "float" else "rest"
                ui.waitForIdle()
                ui.mainClock.autoAdvance = false
                try {
                    ui.onRoot().capturePage("$name-00")
                    // Step the real list through the title band, then hold it still
                    // long enough to see the entire fade after returning to the top.
                    val distance = with(ui.density) { 112.dp.roundToPx() }
                    for (i in 1..15) {
                        repeat(3) { sub ->
                            val step = (i - 1) * 3 + sub + 1
                            if (step <= 18) ui.runOnUiThread {
                                list.requestScrollToItem(0, distance * (if (enter) step else 18 - step) / 18)
                            }
                            ui.mainClock.advanceTimeByFrame()
                        }
                        ui.onRoot().capturePage("$name-${i.toString().padStart(2, '0')}")
                    }
                } finally { ui.mainClock.autoAdvance = true }
                ui.runOnIdle { assertEquals(enter, list.canScrollBackward) }
                assertEquals(bounds, button.assertIsDisplayed().getUnclippedBoundsInRoot())
                ui.onRoot().capturePage("$name-end")
            }
        }
    }

    @Test fun updateNotesKeepEmphasisAndThreeHighlights() {
        val notes = "### 漢化包與操作\n- 在**概觀**切換漢化。\n- 顯示**套用進度**。\n- 更新提示。\n- 第四項。"
        val suppress = mutableStateOf(false)
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                SystemCanvas { Column {
                    SystemAppUpdatePromptContent("1.2.5-beta.2", "1.2.5", "beta", notes,
                        suppress.value, { suppress.value = it }, {}, {})
                    UpdateNotesEntry(notes)
                } }
            }
        }
        ui.onNodeWithText("在概觀切換漢化。").assertIsDisplayed()
        ui.onNodeWithText("第四項。", substring = true).assertDoesNotExist()
        ui.onNodeWithText("不再顯示").performClick().assertIsOn()
        ui.onRoot().capturePage("navigation-highlights")
        ui.onNodeWithText("更新說明").performClick()
        val full = ui.onNodeWithText("第四項。", substring = true).assertIsDisplayed()
        val body = full.fetchSemanticsNode().config[SemanticsProperties.Text].single()
        assertEquals(listOf("漢化包與操作", "概觀", "套用進度"), body.spanStyles.filter {
            it.item.fontWeight == androidx.compose.ui.text.font.FontWeight.Bold
        }.map { body.text.substring(it.start, it.end) })
        full.capturePage("navigation-notes")
        ui.onNodeWithText("完成").performClick()
        ui.onNodeWithText("第四項。", substring = true).assertDoesNotExist()
    }

    @Test fun appearanceDropdownsKeepSettingsValues() {
        val mode = mutableStateOf("system")
        val bar = mutableStateOf("floating")
        val blur = mutableStateOf(true)
        ui.setContent {
            SystemUiTheme(SystemUiStyle.HyperOS4, "light") {
                Scaffold { _ ->
                    SystemDisplaySettingsPanel(mode.value, SystemUiStyle.HyperOS4, {}, bar.value,
                        { bar.value = it }, blur.value, {}, false, {}, { mode.value = it })
                }
            }
        }
        ui.onNodeWithText("深淺模式").performClick()
        ui.onRoot().capturePage("navigation-theme")
        ui.onNodeWithText("深色").performClick()
        ui.onNodeWithText("底欄樣式").performClick()
        ui.onNodeWithText("標準底欄").performClick()
        ui.runOnIdle { assertEquals("dark", mode.value); assertEquals("standard", bar.value); blur.value = false }
        ui.onNodeWithText("背景模糊已關閉").assertIsDisplayed()
        ui.onNodeWithText("使用標準玻璃效果").assertDoesNotExist()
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
        ui.onRoot().capturePage("navigation-batch")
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
