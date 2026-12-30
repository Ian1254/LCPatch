package com.lcpatch

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

// Null outside a page's Scaffold (e.g. an activity-wide confirmation dialog).
internal class PageChrome(val glass: Backdrop?, val haze: HazeState?)
internal val LocalPageChrome = staticCompositionLocalOf<PageChrome?> { null }

@Composable
internal fun LogMenuButton(anchor: GlassPopupAnchor, busy: Boolean, expanded: Boolean, open: () -> Unit) {
    val modifier = Modifier.glassPopupAnchor(anchor, 24.dp).semantics {
        contentDescription = if (busy) "正在收集診斷" else "更多日誌操作"
        stateDescription = if (expanded) "已展開" else "已收合"
    }
    if (busy) {
        Box(modifier.size(48.dp).semantics { disabled() }, androidx.compose.ui.Alignment.Center) {
            Icon(AppSymbols.More, null, Modifier.size(24.dp), tint = MiuixTheme.colorScheme.disabledOnSecondaryVariant)
        }
    } else {
        GlassIconButton(onClick = open, modifier = modifier, size = 48.dp, backdrop = LocalPageChrome.current?.glass) {
            Icon(AppSymbols.More, null, Modifier.size(24.dp).glassPopupAnchorContent(anchor))
        }
    }
}

internal fun logMenuEntry(busy: Boolean, share: () -> Unit, save: () -> Unit, clear: () -> Unit) =
        DropdownEntry(listOf(
            DropdownItem("匯出診斷文件", enabled = !busy, children = listOf(
                DropdownItem("分享診斷文件", enabled = !busy, onClick = share),
                DropdownItem("儲存診斷文件", enabled = !busy, onClick = save)
            )),
            DropdownItem("清除日誌", enabled = !busy, onClick = clear)
        ))

// Host both menu levels above the Scaffold, never inside the bar or the capture layer.
@Composable
internal fun BoxScope.LogMenu(anchor: GlassPopupAnchor, show: Boolean, busy: Boolean, dismiss: () -> Unit,
    share: () -> Unit, save: () -> Unit, clear: () -> Unit) {
    val entry = remember(busy, share, save, clear) { logMenuEntry(busy, share, save, clear) }
    GlassIconDropdownMenu(show = show, onDismissRequest = dismiss, anchor = anchor,
        anchorContent = { Icon(AppSymbols.More, null, Modifier.size(24.dp)) },
        entry = entry, backdrop = LocalPageChrome.current?.glass)
}

/** A custom trigger still gets Miuix's dropdown placement, Back handling and exit animation. */
@Composable
internal fun BoxScope.PageDropdown(open: Boolean, dismiss: () -> Unit, entry: () -> DropdownEntry) {
    val mounted = remember { mutableStateOf(false) }
    if (!open && !mounted.value) return
    val scene = LocalPageChrome.current?.glass
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Spacer(Modifier.matchParentSize().onGloballyPositioned { bounds = it.boundsInWindow() })
    LaunchedEffect(open, bounds.isEmpty) { if (open && !bounds.isEmpty) mounted.value = true }
    if (!mounted.value) return
    // The Scaffold hosts this content in a different composition. Read the current
    // data there even if the first frame showed only the loading placeholder.
    // Keep the last visible rows throughout collapse, even if dismissal cancels a load.
    val current = entry()
    val items by remember { mutableStateOf(current) }.apply { if (open) value = current }
    val expanded by rememberUpdatedState(open)
    val onDismiss by rememberUpdatedState(dismiss)
    PopupLayout(visible = mounted, enableWindowDim = false, enableBackHandler = false,
        enterTransition = EnterTransition.None, exitTransition = ExitTransition.None,
        renderInRootScaffold = true, enableTouchBlocking = open) {
        Box(Modifier.fillMaxSize()) {
            GlassDropdownPopup(entry = items, show = expanded, onDismissRequest = onDismiss,
                anchorBounds = bounds, backdrop = scene, onDismissFinished = { mounted.value = false })
        }
    }
}
