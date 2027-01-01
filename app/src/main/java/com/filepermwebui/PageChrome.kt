package com.lcpatch

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.clickable
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.PopupLayout

// Null outside a page's Scaffold (e.g. an activity-wide confirmation dialog).
internal class PageChrome(val glass: Backdrop?, val haze: HazeState?)
internal val LocalPageChrome = staticCompositionLocalOf<PageChrome?> { null }

internal val PageActionSize = 48.dp
private val PageGlyphSize = 24.dp
// Null lets GlassTopAppBar drive its own transition. The pager and Haze bars
// supply their list state because they do not install a Miuix glass header.
internal val LocalActionScrolled = compositionLocalOf<Boolean?> { null }

@Composable
internal fun PageAction(icon: ImageVector, label: String, onClick: () -> Unit,
    enabled: Boolean = true, modifier: Modifier = Modifier, anchor: GlassPopupAnchor? = null) {
    val ink = MiuixTheme.colorScheme.onSurface
    val frame = modifier.size(PageActionSize).semantics {
        contentDescription = label
        role = Role.Button
        if (!enabled) disabled()
    }
    if (enabled) {
        val scrolled = LocalActionScrolled.current
        val surface = if (scrolled == null) 1f else animateFloatAsState(
            targetValue = if (scrolled) 1f else 0f,
            animationSpec = GlassMotion.topBarButtonFloat(), label = "pageButtonFloat"
        ).value
        GlassIconButton(onClick = onClick, modifier = frame, size = PageActionSize,
            backdrop = LocalPageChrome.current?.glass, surfaceAlpha = surface) {
            val glyph = Modifier.size(PageGlyphSize)
            Icon(icon, null, if (anchor == null) glyph else glyph.glassPopupAnchorContent(anchor), tint = ink)
        }
    } else {
        IconButton(onClick = onClick, modifier = frame, enabled = false) {
            Icon(icon, null, Modifier.size(PageGlyphSize), tint = ink.copy(alpha = .38f))
        }
    }
}

@Composable
internal fun LogMenuButton(anchor: GlassPopupAnchor, busy: Boolean, expanded: Boolean, open: () -> Unit) {
    val modifier = Modifier.glassPopupAnchor(anchor, PageActionSize / 2).semantics {
        stateDescription = if (expanded) "已展開" else "已收合"
    }
    PageAction(AppSymbols.More, if (busy) "正在收集診斷" else "更多日誌操作", open, !busy, modifier, anchor)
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
        anchorContent = { Icon(AppSymbols.More, null, Modifier.size(PageGlyphSize)) },
        entry = entry, backdrop = LocalPageChrome.current?.glass)
}

/** A custom trigger still gets Miuix's dropdown placement, Back handling and exit animation. */
@Composable
internal fun BoxScope.PageDropdown(open: Boolean, dismiss: () -> Unit, belowStart: Boolean = false, loading: Boolean = false,
    entry: () -> DropdownEntry) {
    val mounted = remember { mutableStateOf(false) }
    if (!open && !mounted.value) return
    val scene = LocalPageChrome.current?.glass
    var bounds by remember { mutableStateOf(Rect.Zero) }
    // Miuix hides the value anchor during expansion. Anchor an empty point, not the title.
    val anchor = if (belowStart) rememberGlassPopupAnchor() else null
    val position = if (anchor != null) Modifier.align(Alignment.BottomStart).size(1.dp).glassPopupAnchorValue(anchor)
        else Modifier.matchParentSize()
    Spacer(position.onGloballyPositioned { bounds = it.boundsInWindow() })
    LaunchedEffect(open, bounds.isEmpty) { if (open && !bounds.isEmpty) mounted.value = true }
    if (!mounted.value) return
    // The Scaffold hosts this content in a different composition. Read the current
    // data there even if the first frame showed only the loading placeholder.
    // Keep the last visible rows throughout collapse, even if dismissal cancels a load.
    val current = entry()
    val items by remember { mutableStateOf(current) }.apply { if (open) value = current }
    val expanded by rememberUpdatedState(open)
    val onDismiss by rememberUpdatedState(dismiss)
    // Block click-through immediately, but skip the placeholder on fast local reads.
    var revealed by remember { mutableStateOf(!loading) }
    LaunchedEffect(open, loading) {
        if (!open && !revealed) mounted.value = false
        else if (open && !revealed) {
            if (loading) kotlinx.coroutines.delay(160)
            revealed = true
        }
    }
    PopupLayout(visible = mounted, enableWindowDim = false, enableBackHandler = false,
        enterTransition = EnterTransition.None, exitTransition = ExitTransition.None,
        renderInRootScaffold = true, enableTouchBlocking = open) {
        Box(Modifier.fillMaxSize()) {
            if (!revealed) {
                BackHandler(enabled = expanded, onBack = onDismiss)
                Spacer(Modifier.fillMaxSize().clickable(interactionSource = null, indication = null, onClick = onDismiss))
            } else if (belowStart) {
                val palette = systemSurfacePalette()
                val material = GlassPopupDefaults.material().copy(
                    third = GlassColorLayer(palette.menu.copy(alpha = .86f), GlassColorBlendMode.SrcOver)
                )
                val colors = MiuixTheme.colorScheme.copy(primary = palette.actionInk, onSurfaceContainerVariant = SecondaryInk)
                MiuixTheme(colors = colors) {
                    // Keep overflow scrolling on small screens without stretching a short menu past its edges.
                    CompositionLocalProvider(LocalOverscrollFactory provides null) {
                        GlassDropdownPopup(entry = items, show = expanded, onDismissRequest = onDismiss,
                            anchorBounds = bounds, anchor = anchor, backdrop = scene,
                            visuals = GlassPopupDefaults.visuals(material = material, containerColor = palette.menu),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
                            onDismissFinished = { mounted.value = false })
                    }
                }
            } else GlassDropdownPopup(entry = items, show = expanded, onDismissRequest = onDismiss,
                anchorBounds = bounds, anchor = anchor, backdrop = scene, onDismissFinished = { mounted.value = false })
        }
    }
}
