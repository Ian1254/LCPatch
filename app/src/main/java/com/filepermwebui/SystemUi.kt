package com.lcpatch

import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.GameConsole
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.window.WindowDialog
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.*
import top.yukonga.miuix.kmp.basic.SmallTitle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.ProgressIndicatorDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.*
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import top.yukonga.miuix.kmp.icon.symbol.ArrowDown
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Document
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.TextButton as MiuixTextButton
import top.yukonga.miuix.kmp.preference.ArrowPreference as MiuixArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference as MiuixSwitchPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference as MiuixDropdownPreference
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

// Both navigation styles take ImageVector. Build each symbol once, not on every pager frame.
internal object AppSymbols {
    val Home by lazy { MiuixIcons.Symbol.HomeScreen.toImageVector() }
    val Logs by lazy { MiuixIcons.Symbol.Document.toImageVector() }
    val Settings by lazy { MiuixIcons.Symbol.Settings.toImageVector() }
    val Back by lazy { MiuixIcons.Symbol.Back.toImageVector() }
    val Down by lazy { MiuixIcons.Symbol.ArrowDown.toImageVector() }
    val More by lazy { MiuixIcons.Symbol.More.toImageVector() }
    val Mods by lazy { MiuixIcons.Symbol.GameConsole.toImageVector() }
    val Delete by lazy { MiuixIcons.Symbol.Delete.toImageVector() }
}

internal enum class SystemUiStyle(val id: String, val label: String) {
    HyperOS4("hyperos4", "hyper");
    companion object {
        fun fromId(value: String?) = entries.firstOrNull { it.id == value || it.label == value } ?: HyperOS4
    }
}
internal val LocalSystemUiStyle = staticCompositionLocalOf { SystemUiStyle.HyperOS4 }
internal val LocalSystemUiDark = staticCompositionLocalOf { false }
private val LocalCardInset = staticCompositionLocalOf { 0.dp }
private val LocalGrouped = staticCompositionLocalOf { false }

internal data class SystemSurfacePalette(val menu: Color,val sheet: Color,val dock: Color,val selected: Color,val actionInk: Color,val secondaryButton: Color)
@Composable internal fun systemSurfacePalette(): SystemSurfacePalette {
    val dark=LocalSystemUiDark.current
    val menu=Color(if(dark) 0xFF2C2C2C else 0xFFFFFFFF)
    return SystemSurfacePalette(menu,Color(if(dark) 0xFF242424 else 0xFFFFFFFF),Color(if(dark) 0xFF151518 else 0xFFF1F3F7),
        MiuixTheme.colorScheme.primary.copy(alpha=if(dark) .26f else .17f).compositeOver(menu),
        Color(if(dark) 0xFF9CC2FF else 0xFF1B5FC7),
        Color(if(dark) 0xFF434343 else 0xFFF0F0F0))
}

@Composable internal fun SystemUiTheme(style: SystemUiStyle, themeMode: String, content: @Composable () -> Unit) {
    val dark = when(themeMode) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
    val controller = remember(themeMode) { ThemeController(colorSchemeMode = when(themeMode) {
        "dark" -> ColorSchemeMode.Dark; "light" -> ColorSchemeMode.Light; else -> ColorSchemeMode.System
    }) }
    CompositionLocalProvider(LocalSystemUiStyle provides SystemUiStyle.HyperOS4, LocalSystemUiDark provides dark) {
        MiuixTheme(controller=controller) {
            CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurface) { SystemWindowSurface(content) }
        }
    }
}

@Composable private fun SystemWindowSurface(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MiuixTheme.colorScheme.surface)) { content() }
}

@Composable internal fun systemPageGutter(): Dp {
    val base = if (LocalSystemUiStyle.current == SystemUiStyle.HyperOS4) 12.dp else 16.dp
    return maxOf(base, (LocalConfiguration.current.screenWidthDp.dp - 600.dp) / 2)
}

@Composable internal fun SystemCanvas(content: @Composable BoxScope.() -> Unit) {
    val base = MiuixTheme.colorScheme.surface
    Box(Modifier.fillMaxSize().background(base), content = content)
}

/** Content panels stay quiet; glass is reserved for floating controls. */
@Composable internal fun SystemCard(modifier: Modifier = Modifier, insideMargin: PaddingValues = PaddingValues(0.dp),
    colors: CardColors = CardDefaults.defaultColors(color=MiuixTheme.colorScheme.surfaceContainer),
    cornerRadius: Dp = Dp.Unspecified, content: @Composable ColumnScope.() -> Unit) {
    val radius=if(cornerRadius==Dp.Unspecified) CardDefaults.CornerRadius else cornerRadius
    CompositionLocalProvider(LocalCardInset provides insideMargin.calculateLeftPadding(LayoutDirection.Ltr), LocalGrouped provides true,
        LocalContentColor provides colors.contentColor) {
        MiuixCard(modifier.fillMaxWidth(), cornerRadius=radius,
            insideMargin=insideMargin,colors=colors,content=content)
    }
}

@Composable internal fun SystemPageHeading(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 12.dp)) {
        Text(title, fontSize = 32.sp, lineHeight = 42.sp,
            fontWeight = if (LocalSystemUiStyle.current == SystemUiStyle.HyperOS4) FontWeight.Normal else FontWeight.SemiBold,
            color = MiuixTheme.colorScheme.onSurface)
        if (subtitle != null) Text(subtitle, modifier = Modifier.padding(top = 4.dp), fontSize = 13.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable internal fun SystemInnerTopBar(title: String,onBack: ()->Unit,showBack: Boolean=true,
    scrollBehavior: top.yukonga.miuix.kmp.basic.ScrollBehavior? = null, scrolled: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}) {
    val chrome = LocalPageChrome.current
    if (chrome?.glass != null) {
        GlassTopAppBar(title = title, isContentScrolled = scrolled, expandable = false,
            progressiveBlur = true, backdrop = chrome.glass, scrollBehavior = scrollBehavior,
            buttonSize = 48.dp, actions = actions, navigationIcon = {
                if (showBack) GlassIconButton(onClick = onBack) { Icon(AppSymbols.Back, "返回") }
            })
    } else {
        TintedBar(null, hazeState = chrome?.haze) {
            top.yukonga.miuix.kmp.basic.SmallTopAppBar(title=title,color=Color.Transparent, actions=actions,
                scrollBehavior=scrollBehavior?:top.yukonga.miuix.kmp.basic.MiuixScrollBehavior(),
                navigationIcon={
                    if(showBack) top.yukonga.miuix.kmp.basic.IconButton(onClick=onBack) { Icon(AppSymbols.Back,"返回") }
                })
        }
    }
}

@Composable internal fun SystemSectionLabel(text: String) {
    SmallTitle(text, insideMargin = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 2.dp),
        textColor = MiuixTheme.colorScheme.onSurfaceVariantSummary)
}

@Composable private fun preferenceInset() = (16.dp - LocalCardInset.current).coerceAtLeast(0.dp)

@Composable private fun Modifier.preferenceDivider(last: Boolean): Modifier {
    if (last || !LocalGrouped.current) return this
    val inset = preferenceInset()
    val divider = MiuixTheme.colorScheme.dividerLine
    return drawBehind {
        drawLine(divider, Offset(inset.toPx(), size.height - .5f), Offset(size.width - inset.toPx(), size.height - .5f), .5.dp.toPx())
    }
}

@Composable internal fun SystemArrowPreference(title: String, summary: String? = null, modifier: Modifier = Modifier,
    enabled: Boolean = true, value: String? = null, last: Boolean = false, authorization: Boolean? = null, onClick: () -> Unit) {
    MiuixArrowPreference(title = title, summary = summary, modifier = modifier.preferenceDivider(last),
        enabled = enabled, onClick = onClick, insideMargin = PaddingValues(horizontal = preferenceInset(), vertical = 14.dp),
        endActions = {
            if (value != null) Text(value, Modifier.widthIn(max = 124.dp), fontSize = 13.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (authorization != null) SystemStatusLabel(if (authorization) "已授權" else "未授權", authorization)
        })
}

/** Text conveys the state; the matching glyph is decorative for accessibility. */
@Composable internal fun SystemStatusLabel(text: String, positive: Boolean? = null, loading: Boolean = false) {
    val color = when(positive) {
        true -> Color(if(LocalSystemUiDark.current) 0xFF75D5A8 else 0xFF24734F)
        false -> Color(if(LocalSystemUiDark.current) 0xFFF47777 else 0xFFB3261E)
        null -> MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    val rotation = if (loading && android.animation.ValueAnimator.areAnimatorsEnabled()) {
        val transition = rememberInfiniteTransition(label="status spinner")
        transition.animateFloat(0f,360f,
            infiniteRepeatable(tween(1000,easing=LinearEasing)),label="status rotation")
    } else null
    val success = !loading && positive == true
    val check by animateFloatAsState(
        if (success) 1f else 0f, if (success) tween(160, easing = LinearEasing) else snap(),
        label = "status check"
    )
    Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.semantics(mergeDescendants=true) {}) {
        Text(text,fontSize=12.sp,lineHeight=18.sp,color=color,maxLines=1)
        if(loading || positive != null) {
            Spacer(Modifier.width(6.dp))
            Canvas(Modifier.size(16.dp).clearAndSetSemantics {}) {
                val stroke=1.5.dp.toPx()
                val inset=stroke/2
                if(loading) drawArc(color,startAngle=(rotation?.value ?: 0f) - 90f,sweepAngle=270f,useCenter=false,
                    topLeft=Offset(inset,inset),size=androidx.compose.ui.geometry.Size(size.width-stroke,size.height-stroke),
                    style=androidx.compose.ui.graphics.drawscope.Stroke(stroke,cap=StrokeCap.Round))
                else {
                    drawCircle(color,radius=(size.minDimension-stroke)/2,
                        style=androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    fun point(x: Float,y: Float)=Offset(size.width*x,size.height*y)
                    if(positive == true) {
                        // The second stroke is twice as long; keep the pen speed constant.
                        val start = point(.27f,.51f)
                        val turn = point(.43f,.66f)
                        val end = point(.74f,.34f)
                        val distance = check * 3f
                        if (distance > 0f) drawLine(color, start, start + (turn - start) * minOf(distance, 1f), stroke, StrokeCap.Round)
                        if (distance > 1f) drawLine(color, turn, turn + (end - turn) * ((distance - 1f) / 2f), stroke, StrokeCap.Round)
                    } else {
                        drawLine(color,point(.34f,.34f),point(.66f,.66f),stroke,StrokeCap.Round)
                        drawLine(color,point(.66f,.34f),point(.34f,.66f),stroke,StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable internal fun SystemSwitchPreference(title: String, summary: String? = null, modifier: Modifier = Modifier,
    enabled: Boolean = true, checked: Boolean, last: Boolean = false, onCheckedChange: (Boolean) -> Unit) {
    MiuixSwitchPreference(checked, onCheckedChange, title, modifier.preferenceDivider(last), summary = summary,
        enabled = enabled, insideMargin = PaddingValues(horizontal = preferenceInset(), vertical = 14.dp))
}

@Composable internal fun SystemButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit) {
    MiuixButton(onClick,modifier.heightIn(min=50.dp),enabled,cornerRadius=16.dp,colors=ButtonDefaults.buttonColorsPrimary(),content=content)
}

@Composable internal fun SystemSecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    MiuixTextButton(text, onClick, modifier, enabled, cornerRadius = 16.dp, minHeight = 50.dp,
        colors = ButtonDefaults.textButtonColors(color = systemSurfacePalette().secondaryButton,
            textColor = MiuixTheme.colorScheme.onSurface))
}

@Composable internal fun SystemTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val ink = systemSurfacePalette().actionInk
    MiuixTextButton(text, onClick, modifier, enabled, cornerRadius = 8.dp, minWidth = 48.dp, minHeight = 48.dp,
        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors = ButtonDefaults.textButtonColors(Color.Transparent, Color.Transparent, ink, ink.copy(alpha = .38f)))
}

// Dialog content remains mounted during exit. Only the first decision is binding.
internal class ModalDecision {
    var shown by mutableStateOf(true)
        private set
    private var pending: (() -> Unit)? = null

    fun choose(action: () -> Unit) {
        if (!shown) return
        shown = false
        pending = action
    }

    fun finish() {
        val action = pending ?: return
        pending = null
        action()
    }
}

private val LocalModalDecision = staticCompositionLocalOf<ModalDecision> { error("Missing SystemModal") }
private val LocalSystemModalClose = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable internal fun SystemModal(title: String, onDismiss: () -> Unit, alert: Boolean = false,
    content: @Composable ColumnScope.() -> Unit) {
    val decision = remember { ModalDecision() }
    val shown = decision.shown
    val latestDismiss by rememberUpdatedState(onDismiss)
    val chrome = LocalPageChrome.current
    val close = remember { { decision.choose { latestDismiss() } } }
    val finished = remember { decision::finish }
    val body: @Composable () -> Unit = {
        CompositionLocalProvider(LocalSystemModalClose provides close, LocalModalDecision provides decision) {
            Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * .78f)
                .verticalScroll(rememberScrollState()), content = content)
        }
    }
    val inset = DpSize(0.dp, 16.dp)
    when {
        alert || chrome == null -> WindowDialog(show = shown, title = title, insideMargin = inset,
            onDismissRequest = close, onDismissFinished = finished, content = body)
        chrome.glass != null -> GlassBottomSheet(show = shown, title = title, backdrop = chrome.glass,
            insideMargin = inset, onDismissRequest = close, onDismissFinished = finished) { body() }
        chrome.haze != null -> {
            val style = remember { HazeBlurStyle { blurRadius(24.dp) } }
            val tint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = .88f)
            OverlayBottomSheet(show = shown, title = title, insideMargin = inset,
                onDismissRequest = close, onDismissFinished = finished, content = body,
                surface = {
                    Modifier.clip(RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius))
                        .hazeBlur(input = HazeInput.Sources(chrome.haze), style = style).background(tint)
                })
        }
        else -> OverlayBottomSheet(show = shown, title = title, insideMargin = inset,
            onDismissRequest = close, onDismissFinished = finished, content = body)
    }
}

/** Dialog actions have their own inset and never paint a full-width footer. */
@Composable internal fun SystemDialogDone(onClick: () -> Unit, text: String = "完成") {
    Box(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=12.dp)) {
        SystemButton(LocalSystemModalClose.current ?: onClick,Modifier.fillMaxWidth()) { Text(text,fontSize=16.sp) }
    }
}

@Composable internal fun SystemConfirmDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    SystemModal(title, onDismiss, alert = true) {
        val decision = LocalModalDecision.current
        Text(message, Modifier.padding(horizontal = 24.dp, vertical = 10.dp), fontSize = 14.sp, lineHeight = 22.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SystemSecondaryButton("取消", LocalSystemModalClose.current ?: onDismiss, Modifier.weight(1f))
            SystemButton({ decision.choose(onConfirm) }, Modifier.weight(1f)) { Text(confirm, fontSize = 16.sp) }
        }
    }
}

@Composable internal fun SystemAppUpdatePrompt(
    release: AppRelease, currentVersion: String, channel: String,
    onDismiss: (Boolean) -> Unit, onUpdate: (Boolean) -> Unit
) {
    var suppress by remember(release.version) { mutableStateOf(false) }
    SystemModal("應用程式更新", onDismiss = { onDismiss(suppress) }) {
        val decision = LocalModalDecision.current
        SystemAppUpdatePromptContent(currentVersion, release.version, channel, release.notes,
            suppress, { if (decision.shown) suppress = it }, checkNotNull(LocalSystemModalClose.current),
            { decision.choose { onUpdate(suppress) } })
    }
}

@Composable internal fun SystemAppUpdatePromptContent(
    currentVersion: String, availableVersion: String, channel: String, releaseNotes: String,
    suppress: Boolean, onSuppress: (Boolean) -> Unit, onClose: () -> Unit, onUpdate: () -> Unit
) {
    val primary = MiuixTheme.colorScheme.primary
    val outline = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val highlights = remember(releaseNotes) {
        releaseNotes.lineSequence().map(String::trim)
            .filter { it.isNotEmpty() && !it.startsWith("#") && it != "---" }
            .map { it.removePrefix("- ").removePrefix("* ").replace("**", "").replace("`", "") }
            .take(3).toList()
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        val versions = listOf(
            "目前版本" to currentVersion,
            "可用版本" to availableVersion,
            "更新渠道" to if (channel == "beta") "測試版" else "正式版"
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            versions.forEachIndexed { index, (label, value) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(label, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 20.sp, color = outline)
                    Text(value, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                        color = if (index == 1) primary else MiuixTheme.colorScheme.onSurface)
                }
            }
        }
        if (highlights.isNotEmpty()) {
            Text("更新內容", Modifier.padding(top = 16.dp, bottom = 6.dp),
                fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                highlights.forEach { change ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("•", color = outline, fontSize = 13.sp, lineHeight = 20.sp)
                        Text(change, fontSize = 13.sp, lineHeight = 20.sp, color = outline)
                    }
                }
            }
        }
        Row(
            Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                .toggleable(suppress, role = Role.Checkbox, onValueChange = onSuppress),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Checkbox(suppress, null, Modifier.clearAndSetSemantics {})
            Text("不再顯示", fontSize = 14.sp, lineHeight = 20.sp)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SystemSecondaryButton("關閉", onClose, Modifier.weight(1f))
            SystemButton(onUpdate, Modifier.weight(1f)) { Text("更新", fontSize = 16.sp) }
        }
    }
}

@Composable internal fun SystemDropdownPreference(title: String, items: List<String>, selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, summary: String? = null, last: Boolean = false) {
    val row = modifier.preferenceDivider(last)
    val scene = LocalPageChrome.current?.glass
    if (scene != null) GlassDropdownPreference(onSelectedIndexChange, items, selectedIndex, title, scene,
        modifier = row, enabled = enabled, summary = summary)
    else MiuixDropdownPreference(title=title,items=items,selectedIndex=selectedIndex,modifier=row,
        enabled=enabled,summary=summary,onSelectedIndexChange=onSelectedIndexChange)
}

@Composable internal fun SystemBottomNavigation(index: Int, labels: List<String>, icons: List<ImageVector>, floating: Boolean,
    backdrop: Backdrop? = null, hazeState: HazeState? = null, targetIndex: Int = index, onSelected: (Int) -> Unit) {
    if(!floating) { SystemStandardBottomNavigation(targetIndex,labels,icons,onSelected,backdrop,hazeState); return }
    val dark = LocalSystemUiDark.current
    val density = LocalDensity.current
    val large = density.fontScale > 1.4f
    val labelHeight = with(density) { 14.sp.toDp() }
    val barHeight = maxOf(54.dp, 40.dp+labelHeight*(if (large) 2 else 1))
    val preferredWidth = (labels.size*88-(labels.size-1)*10+6).dp
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottom = maxOf(24.dp, inset + 8.dp)
    if (hazeState == null) {
        val items = remember(labels, icons) {
            labels.mapIndexed { i, label -> GlassNavigationItem(icon = icons[i], label = label) }
        }
        Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = bottom), Alignment.Center) {
            GlassNavigationBar(
                items = items, selectedIndex = targetIndex, onSelect = onSelected, backdrop = backdrop,
                modifier = Modifier.widthIn(max = preferredWidth), height = barHeight,
                defaultWindowInsetsPadding = false
            )
        }
        return
    }
    // GlassNavigationBar's opaque fallback would hide the compatibility blur.
    val itemHeight = barHeight - 6.dp
    val gap = (-10).dp
    val shape = CircleShape
    val hazeStyle = remember { HazeBlurStyle { blurRadius(20.dp) } }
    val glass = Modifier.hazeBlur(input = HazeInput.Sources(hazeState), style = hazeStyle)
    val tint = (if (dark) Color(0xFF272727) else Color.White).copy(alpha = .56f)
    val rim = if(dark) Brush.linearGradient(listOf(Color.White.copy(alpha=.4f),Color.White.copy(alpha=.1f),Color.White.copy(alpha=.2f)))
        else Brush.linearGradient(listOf(Color.Black.copy(alpha=.18f),Color.Black.copy(alpha=.08f),Color.Black.copy(alpha=.14f)))
    val sources = remember(labels.size) { List(labels.size) { MutableInteractionSource() } }
    val pressed = sources.map { it.collectIsPressedAsState().value }
    val hovered = sources.map { it.collectIsHoveredAsState().value || it.collectIsFocusedAsState().value }
    Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = bottom), Alignment.Center) {
        BoxWithConstraints(Modifier.widthIn(max = preferredWidth).fillMaxWidth()
            .shadow(if(dark) 10.dp else 14.dp, shape, ambientColor = Color.Black.copy(alpha = if(dark) .18f else .24f), spotColor = Color.Black.copy(alpha = if(dark) .18f else .24f))
            .clip(shape).then(glass).background(tint)
            .border(if(dark) .8.dp else 1.dp,rim,shape).padding(3.dp)) {
            val cell = (maxWidth-gap*(labels.size-1))/labels.size
            val stride = cell+gap
            val stridePx = with(density) { stride.toPx() }
            val physics = remember(labels.size) { BottomBarPhysics(targetIndex.toFloat(), labels.size) }
            var revision by remember { mutableIntStateOf(0) }
            var dragging by remember { mutableStateOf(false) }
            val latestTarget by rememberUpdatedState(targetIndex)
            val latestSelected by rememberUpdatedState(onSelected)
            LaunchedEffect(targetIndex) {
                if (!android.animation.ValueAnimator.areAnimatorsEnabled()) physics.snapTo(targetIndex) else physics.select(targetIndex)
                revision++
            }
            LaunchedEffect(physics) {
                snapshotFlow { revision }.collect {
                    var previous = withFrameNanos { it }
                    while (physics.active || physics.dragging) {
                        val now = withFrameNanos { it }
                        if (!physics.dragging && !android.animation.ValueAnimator.areAnimatorsEnabled()) physics.snapTo(latestTarget)
                        else physics.advance((now-previous)/1_000_000_000f)
                        previous = now; revision++
                    }
                }
            }
            @Suppress("UNUSED_VARIABLE") val frame = revision
            val left = physics.leftPosition*stride
            val width = (physics.rightPosition-physics.leftPosition)*stride+(cell-stride)
            val stateIndex = if (dragging) physics.dragPosition.roundToInt().coerceIn(0,labels.lastIndex) else targetIndex.coerceIn(0,labels.lastIndex)
            val isPressed = pressed[stateIndex] || dragging
            val press by animateFloatAsState(if (isPressed) 1f else 0f, spring(.7f,250f), label = "nav-press")
            val alpha by animateFloatAsState(if (isPressed) { if (dark) .26f else .16f }
                else if (hovered[stateIndex]) { if (dark) .20f else .10f } else if (dark) .12f else .06f,
                tween(150), label = "nav-state-alpha")
            Box(Modifier.offset(x=left).width(width).height(itemHeight).graphicsLayer {
                scaleX = (width.toPx()-6.dp.toPx()*press).coerceAtLeast(width.toPx()*.5f)/width.toPx()
                scaleY = (itemHeight.toPx()-6.dp.toPx()*press)/itemHeight.toPx()
            }.background((if (dark) Color.White else Color.Black).copy(alpha=alpha), RoundedCornerShape(itemHeight/2)))
            val latestLeft by rememberUpdatedState(with(density) { left.toPx() })
            val latestRight by rememberUpdatedState(with(density) { (left+width).toPx() })
            var previousTime by remember { mutableStateOf(0L) }
            Row(Modifier.fillMaxWidth().pointerInput(stridePx, physics) {
                detectHorizontalDragGestures(onDragStart = { point ->
                    dragging = point.x in latestLeft..latestRight
                    if (dragging) { physics.beginDrag(); previousTime = android.os.SystemClock.uptimeMillis(); revision++ }
                }, onDragCancel = { dragging=false; physics.select(latestTarget); revision++ }, onDragEnd = {
                    if (dragging) { val selected=physics.dragPosition.roundToInt().coerceIn(0,labels.lastIndex)
                        physics.select(selected); latestSelected(selected) }
                    dragging=false; revision++
                }) { change, delta ->
                    if (dragging) { change.consume(); physics.dragBy(delta/stridePx,(change.uptimeMillis-previousTime)/1000f)
                        previousTime=change.uptimeMillis; revision++ }
                }
            }, horizontalArrangement=Arrangement.spacedBy(gap)) {
                labels.forEachIndexed { i,label ->
                    val selected=i==index
                    val ink by animateColorAsState((if(dark) Color.White else Color.Black).copy(alpha=if(selected) .9f else .6f),tween(180),label="tab-ink")
                    Column(Modifier.width(cell).height(itemHeight).clip(CircleShape)
                        .selectable(selected,interactionSource=sources[i],indication=null,role=Role.Tab) { onSelected(i) },
                        horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.Center) {
                        Icon(icons[i],null,Modifier.size(28.dp),tint=ink)
                        Text(label,color=ink,fontSize=11.sp,lineHeight=14.sp,
                            maxLines=if(large) 2 else 1,fontWeight=FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable internal fun SystemLogGuide(total: Int, errors: Int, warnings: Int) {
    var details by remember { mutableStateOf(false) }
    SystemCard {
        SystemArrowPreference("診斷與記錄說明",last=true,value=if(total==0) "尚無記錄" else "共 $total 筆",onClick={details=true})
    }
    if(details) SystemModal("診斷與記錄說明",{details=false}) {
        Column(Modifier.padding(horizontal=24.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("分享或儲存時會重新收集遊戲相關系統記錄。文件會標示每項資料是否取得、逾時或權限不足；沒有模組事件時也可以匯出。",fontSize=14.sp,lineHeight=22.sp)
            Text("共 $total 筆 · 錯誤 $errors · 警告 $warnings",fontSize=14.sp)
            if(total==0) Text("尚無模組事件不代表遊戲沒有閃退，仍可分享診斷文件取得系統收集結果。",fontSize=14.sp,lineHeight=22.sp)
        }
        SystemDialogDone({details=false})
    }
}

@Composable internal fun SystemModeHelp(last: Boolean=true) {
    var details by remember { mutableStateOf(false) }
    SystemArrowPreference("運作方式說明",last=last,onClick={details=true})
    if(details) SystemModal("運作方式說明",{details=false}) {
        Text("切換至無 Root 時會暫停 Root 漢化與遊戲模組，切回時還原。無 Root 模式需要 Stellar 授權。",
            Modifier.padding(horizontal=24.dp,vertical=8.dp),fontSize=14.sp,lineHeight=22.sp)
        SystemDialogDone({details=false})
    }
}

@Composable internal fun SystemSecondaryEntry(title: String, value: String? = null, last: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    var details by remember { mutableStateOf(false) }
    SystemArrowPreference(title,value=value,last=last,onClick={details=true})
    if(details) SystemModal(title,{details=false}) {
        Column(Modifier.fillMaxWidth().padding(horizontal=24.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
        SystemDialogDone({details=false})
    }
}

internal data class LogDateGroup(val label: String,val events: List<LogEvent>)
internal fun groupLogEventsByDate(events: List<LogEvent>,zone: java.time.ZoneId): List<LogDateGroup> =
    events.groupBy {event ->runCatching {
        java.time.Instant.parse(event.time).atZone(zone).toLocalDate().format(java.time.format.DateTimeFormatter.ofPattern("yyyy/MM/dd"))
    }.getOrDefault("日期未知")}.map {LogDateGroup(it.key,it.value)}

@Composable internal fun SystemLogRecord(event: LogEvent,first: Boolean,last: Boolean) {
    val shape=RoundedCornerShape(topStart=if(first) 24.dp else 0.dp,topEnd=if(first) 24.dp else 0.dp,
        bottomStart=if(last) 24.dp else 0.dp,bottomEnd=if(last) 24.dp else 0.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(MiuixTheme.colorScheme.surfaceContainer)) {
        SystemLogEntry(event)
        if(!last) Box(Modifier.fillMaxWidth().padding(horizontal=20.dp).height(.5.dp).background(MiuixTheme.colorScheme.dividerLine))
    }
}

/** Compact summaries in the top-level log; technical fields live in a secondary dialog. */
@Composable internal fun SystemLogEntry(event: LogEvent) {
    var details by remember(event) { mutableStateOf(false) }
    val time = remember(event.time) { runCatching {
        java.time.Instant.parse(event.time).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern("MM/dd HH:mm:ss"))
    }.getOrDefault(event.time) }
    val ink=when(event.level) {
        "ERROR" -> Color(if(LocalSystemUiDark.current) 0xFFED8891 else 0xFFB73845)
        "WARN" -> Color(if(LocalSystemUiDark.current) 0xFFE6B469 else 0xFF8F5A13)
        else -> MiuixTheme.colorScheme.onSurface
    }
    Column(Modifier.fillMaxWidth().clickable(role=Role.Button) { details=true }.padding(horizontal=20.dp,vertical=16.dp)) {
        Text(event.message,fontSize=14.sp,lineHeight=22.sp,color=ink,maxLines=2,overflow=TextOverflow.Ellipsis)
        Text(time,Modifier.padding(top=6.dp),fontSize=12.sp,color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
    if(details) SystemModal("記錄詳情",{details=false}) {
        Column(Modifier.padding(horizontal=24.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(event.message,fontSize=15.sp,lineHeight=23.sp)
            Text("等級：${event.level}\n事件：${event.code}\n時間：${event.time}"+
                if(event.process.isBlank()) "" else "\n程序：${event.process}",fontSize=13.sp,lineHeight=21.sp,
                color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        SystemDialogDone({details=false})
    }
}

internal data class OverviewUiState(
    val name: String, val script: String, val language: String, val enabled: Boolean,
    val rootMode: Boolean, val gameInstalled: Boolean, val gameVersion: String, val busy: Boolean,
    val scopeStatus: String, val rootStatus: String, val loadStatus: String,
    val ready: Boolean, val fontReady: Boolean, val jsonFiles: Int, val coverage: String, val packVersion: String? = null,
    val loadReady: Boolean = false, val checkingRuntime: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun SystemTranslationPanel(state: OverviewUiState, onEnabled: (Boolean) -> Unit,
    onLaunch: () -> Unit, onDownload: () -> Unit, workProgress: ApplyProgress? = null, selectedPack: DownloadedTranslation? = null,
    onChoosePack: (() -> Unit)? = null,
    hasPackUpdate: Boolean = false, packMenu: @Composable BoxScope.() -> Unit = {},
    downloadedUpdate: DownloadedTranslation? = null, onApplyUpdate: (DownloadedTranslation) -> Unit = {}) {
    val selected = state.name != "尚未選擇"
    SystemCard {
        if(state.rootMode) SystemSwitchPreference("啟用漢化", checked = state.enabled,
            enabled = !state.busy, onCheckedChange = onEnabled)
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Box(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    val name = if (selected) state.name else selectedPack?.name ?: "選擇漢化包"
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
                            .then(if (onChoosePack != null) Modifier.clickable(enabled = !state.busy, role = Role.DropdownList, onClick = onChoosePack) else Modifier),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(name, Modifier.weight(1f, fill = false), fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium)
                        if (onChoosePack != null) Icon(AppSymbols.Down, null, Modifier.size(18.dp),
                            tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                    if (selected || workProgress != null) {
                        Spacer(Modifier.width(12.dp))
                        val healthy=state.enabled && (!state.rootMode || state.ready && state.fontReady)
                        val loading = workProgress != null || (state.enabled && state.checkingRuntime)
                        SystemStatusLabel(
                            text = when {
                                workProgress != null -> "正在套用"
                                !state.enabled -> "已停用"
                                state.checkingRuntime -> "正在檢查"
                                healthy -> "已啟用"
                                else -> "需要重新套用"
                            },
                            positive=if(loading) null else healthy,
                            loading=loading)
                    }
                }
                packMenu()
            }
            FlowRow(Modifier.padding(top = 5.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if(selectedPack != null && !selected) packVersionLabel(selectedPack.version) else if(selectedPack != null && selectedPack.name != state.name) "${selectedPack.name} · ${packVersionLabel(selectedPack.version)}" else if(selected) packVersionLabel(state.packVersion) else "下載漢化包後即可直接套用。",
                    fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                if (hasPackUpdate || downloadedUpdate != null) Text(
                    if (downloadedUpdate != null) "已下載 ${downloadedUpdate.version}，尚未套用" else "有可用更新", fontSize = 13.sp, lineHeight = 20.sp,
                    color = Color(if (LocalSystemUiDark.current) 0xFFF47777 else 0xFFB3261E))
            }
            if (downloadedUpdate != null) {
                SystemSecondaryButton("套用已下載更新", { onApplyUpdate(downloadedUpdate) },
                    Modifier.fillMaxWidth().padding(bottom = 12.dp), enabled = !state.busy)
            }
            if(workProgress != null) SystemLanguageProgress(workProgress)
            SystemButton(if (state.gameInstalled) onLaunch else onDownload, Modifier.fillMaxWidth(), enabled = !state.busy) {
                Text(if (state.gameInstalled) "啟動遊戲" else "取得漢化資源", fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable internal fun BoxScope.SystemPackMenu(open: Boolean, packs: List<DownloadedTranslation>, loading: Boolean,
    activePath: String?, activeName: String, activeVersion: String?,
    onDismiss: () -> Unit, onDownload: () -> Unit, onApply: (DownloadedTranslation) -> Unit) {
    PageDropdown(open, onDismiss) {
        packMenuEntry(packs, loading, activePath, activeName, activeVersion, onDownload, onApply)
    }
}

internal fun packMenuEntry(packs: List<DownloadedTranslation>, loading: Boolean,
    activePath: String?, activeName: String, activeVersion: String?,
    onDownload: () -> Unit, onApply: (DownloadedTranslation) -> Unit) = DropdownEntry(when {
        loading -> listOf(DropdownItem("正在讀取漢化包…", enabled = false))
        packs.isEmpty() -> listOf(DropdownItem("下載漢化", onClick = onDownload))
        else -> packs.map { pack -> DropdownItem(pack.name, summary = pack.version,
            selected = isCurrentPack(pack, activePath, activeName, activeVersion), onClick = { onApply(pack) }) }
    })

internal fun isCurrentPack(pack: DownloadedTranslation, activePath: String?, activeName: String, activeVersion: String?): Boolean =
    (activePath?.let { it == pack.path } ?: (pack.name == activeName)) && pack.version != null && pack.version == activeVersion

@Composable internal fun SystemQuickActions(onDownload: () -> Unit, onDownloaded: () -> Unit) {
    SystemCard {
        SystemArrowPreference("下載漢化", onClick = onDownload)
        SystemArrowPreference("已下載漢化", last=true,onClick = onDownloaded)
    }
}

@Composable internal fun SystemEnvironmentPanel(state: OverviewUiState, onCheckScope: () -> Unit,
    onRequestRoot: () -> Unit, onAuthorize: () -> Unit, loadAction: String) {
    var showDetails by remember { mutableStateOf(false) }
    var translationDetails by remember {mutableStateOf(false)}
    val authorized = if (state.rootMode) state.scopeStatus == "已啟用" && state.rootStatus == "已授權" else state.loadReady
    SystemCard {
        SystemArrowPreference(if (state.rootMode) "環境與權限" else "Stellar 與權限",
            authorization = authorized, onClick = {
                showDetails = true
                if(state.rootMode) { onCheckScope();onRequestRoot() }
            })
        SystemArrowPreference("漢化詳情",last=true,onClick={translationDetails=true})
    }
    if (translationDetails) SystemModal("漢化詳情", { translationDetails = false }) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("遊戲版本：${state.gameVersion}", fontSize = 14.sp)
            Text("遊戲語言請設為「${state.language}」", fontSize = 14.sp)
            if (state.rootMode) {
                Text("已準備 ${state.jsonFiles} 個文字資源；${if (state.fontReady) "字型已準備" else "字型尚未準備"}", fontSize = 14.sp)
                Text(state.coverage, fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            } else Text("${packVersionLabel(state.packVersion)}；${if(state.enabled) "已套用" else "尚未套用"}", fontSize = 14.sp)
        }
        SystemDialogDone({ translationDetails = false })
    }
    if (showDetails) SystemModal(if (state.rootMode) "環境與權限" else "Stellar 與權限", { showDetails = false }) {
        SystemEnvironmentDialogBody(state,onAuthorize,loadAction) { showDetails=false }
    }
}

@Composable internal fun SystemEnvironmentDialogBody(state: OverviewUiState,
    onAuthorize: ()->Unit,loadAction: String,onClose: ()->Unit) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Limbus Company  ${state.gameVersion}", fontSize = 14.sp)
            if(state.rootMode) {
                Text("模組作用域：${state.scopeStatus}",fontSize=14.sp)
                Text("Root 權限：${state.rootStatus}",fontSize=14.sp)
            } else Text(state.loadStatus,fontSize=14.sp)
        }
        if(!state.rootMode) Box(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=8.dp)) {
            SystemSecondaryButton(loadAction,onAuthorize,Modifier.fillMaxWidth(),enabled=!state.busy)
        }
        SystemDialogDone(onClose)
}

/** Shared action states preserve readable text at large system font sizes. */
@Composable internal fun SystemProgressActionButton(text: String, progress: Float? = null, busy: Boolean = false,
    enabled: Boolean = true, onClick: () -> Unit) {
    val primary = MiuixTheme.colorScheme.primary
    val fraction = progress?.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
    val shape = RoundedCornerShape(if (LocalSystemUiStyle.current == SystemUiStyle.HyperOS4) 16.dp else 50.dp)
    val ink = MiuixTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
        .background(if (busy) primary.copy(alpha=.14f).compositeOver(MiuixTheme.colorScheme.surfaceContainer)
            else if (enabled) primary else ink.copy(alpha=.08f))
        .semantics {
            role = Role.Button
            if (busy) {
                stateDescription = "處理中"
                progressBarRangeInfo = if (fraction == null) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(fraction, 0f..1f)
            }
        }.clickable(enabled = enabled && !busy, onClick = onClick), Alignment.Center) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, Modifier.weight(1f, fill = false), color = if (busy) ink else if (enabled) Color.White else ink.copy(alpha = .38f),
                fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (busy && fraction == null) top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator(
                color = ink, size = 16.dp, modifier = Modifier.clearAndSetSemantics {}
            )
        }
        if (busy && fraction != null && fraction > 0f) {
            // Only interpolate the paint. Semantics, completion and stage resets are immediate.
            val fill by animateFloatAsState(fraction, tween(100, easing = LinearOutSlowInEasing), label = "action progress")
            Box(Modifier.matchParentSize().drawWithContent {
                val edge = if (fraction == 1f) 1f else minOf(fill, fraction)
                clipRect(right = size.width * edge) {
                    drawRect(primary)
                    this@drawWithContent.drawContent()
                }
            }, contentAlignment = Alignment.Center) {
                Text(text, Modifier.clearAndSetSemantics {}.padding(horizontal = 16.dp, vertical = 12.dp), color = Color.White,
                    fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

/** Compact one-row notice; long text opens secondary details rather than growing the banner. */
@Composable internal fun SystemNotice(message: String, error: Boolean, retry: (() -> Unit)?, modifier: Modifier = Modifier,
    onDetailsVisibleChange: (Boolean)->Unit = {}) {
    var details by remember(message) { mutableStateOf(false) }
    val closeDetails: ()->Unit = { details=false;onDetailsVisibleChange(false) }
    DisposableEffect(Unit) { onDispose { onDetailsVisibleChange(false) } }
    val measurer = rememberTextMeasurer()
    val style = TextStyle(fontSize = 13.sp, lineHeight = 20.sp)
    BoxWithConstraints(modifier.widthIn(max = 480.dp), contentAlignment = Alignment.Center) {
        val textWidth = (constraints.maxWidth - with(LocalDensity.current) { 36.dp.roundToPx() }).coerceAtLeast(1)
        val singleLine = remember(message) { message.replace(Regex("\\s+"), " ").trim() }
        val candidates = listOf(singleLine, if (error) "操作未完成，查看詳情" else "查看通知詳情", "詳情")
        val label = candidates.firstOrNull {
            !measurer.measure(it, style = style, maxLines = 1, softWrap = false,
                constraints = Constraints(maxWidth = textWidth)).hasVisualOverflow
        } ?: "詳情"
        Box(Modifier.heightIn(min = 48.dp).shadow(6.dp, CircleShape).clip(CircleShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button) { details=true;onDetailsVisibleChange(true) }
            .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = message }
            .padding(horizontal = 18.dp, vertical = 8.dp), Alignment.Center) {
            Text(label, Modifier.clearAndSetSemantics {}, style = style,
                maxLines = 1, softWrap = false)
        }
    }
    if(details) SystemModal("通知詳情",closeDetails) {
        Text(message,Modifier.padding(horizontal=24.dp,vertical=8.dp),fontSize=14.sp,lineHeight=22.sp)
        if(error && retry!=null) Box(Modifier.fillMaxWidth().padding(horizontal=24.dp,vertical=8.dp)) {
            SystemSecondaryButton("重試",{closeDetails();retry()},Modifier.fillMaxWidth())
        }
        SystemDialogDone(closeDetails)
    }
}

/** Reserve the same navigation clearance on every screen. */
@Composable internal fun systemNoticeBottomOffset(): Dp {
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    val labelHeight = with(density) { 14.sp.toDp() }
    val barHeight = maxOf(54.dp, 40.dp + labelHeight * if (density.fontScale > 1.4f) 2 else 1)
    return maxOf(24.dp, inset + 8.dp) + barHeight + 8.dp
}

@Composable internal fun SystemDisplaySettingsPanel(
        themeMode: String,
        systemUiStyle: SystemUiStyle,
        onSystemUiStyle: (SystemUiStyle) -> Unit,
        navigationStyle: String,
        onNavigationStyle: (String) -> Unit,
        blurEnabled: Boolean,
        onBlurEnabled: (Boolean) -> Unit,
        hazeRendererEnabled: Boolean,
        onHazeRendererEnabled: (Boolean) -> Unit,
        onThemeMode: (String) -> Unit
    ) {
    SystemCard {
                SystemDropdownPreference(
                    modifier = Modifier,
                    title = "深淺模式",
                    items = listOf("跟隨系統", "淺色", "深色"),
                    selectedIndex = when (themeMode) { "light" -> 1; "dark" -> 2; else -> 0 },
                    onSelectedIndexChange = { onThemeMode(when (it) { 1 -> "light"; 2 -> "dark"; else -> "system" }) }
                )
                SystemDropdownPreference(
                    modifier = Modifier,
                    title = "底欄樣式",
                    items = listOf("標準底欄", "懸浮底欄"),
                    selectedIndex = if (navigationStyle == "floating") 1 else 0,
                    onSelectedIndexChange = { onNavigationStyle(if (it == 1) "floating" else "standard") }
                )
                SystemSwitchPreference(
                    modifier = Modifier,
                    title = "背景模糊",
                    summary = if (blurEnabled) "頂欄、懸浮底欄、選單與面板使用模糊效果" else "使用清晰的純色背景",
                    checked = blurEnabled,
                    onCheckedChange = onBlurEnabled
                )
                SystemSwitchPreference(
                    modifier = Modifier,
                    title = "相容模糊", last=true,
                    summary = if (hazeRendererEnabled) "使用較柔和的模糊；效果不合適時可以關閉"
                        else "使用標準玻璃效果",
                    enabled = blurEnabled,
                    checked = hazeRendererEnabled,
                    onCheckedChange = onHazeRendererEnabled
                )

    }
}

/** Released Miuix container and resting item treatment, with no pressed tint or ripple. */
@Composable internal fun SystemStandardBottomNavigation(index: Int, labels: List<String>, icons: List<ImageVector>, onSelected: (Int)->Unit,
    backdrop: Backdrop? = null,hazeState: HazeState? = null) {
    top.yukonga.miuix.kmp.basic.NavigationBar(color=MiuixTheme.colorScheme.surfaceContainer) {
        labels.forEachIndexed { i,label ->
            NavigationBarItem(selected = i == index, onClick = { onSelected(i) }, icon = icons[i], label = label)
        }
    }
}

@Composable internal fun SystemLanguageProgress(progress: ApplyProgress?) {
    Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=8.dp)) {
        top.yukonga.miuix.kmp.basic.LinearProgressIndicator(progress = progress?.fraction,
            modifier = Modifier.fillMaxWidth(),
            colors = ProgressIndicatorDefaults.progressIndicatorColors(foregroundColor = MiuixTheme.colorScheme.primary))
        Text(progress?.let(::formatApplyProgress) ?: "正在準備…",
            Modifier.padding(top=6.dp).semantics { liveRegion=LiveRegionMode.Polite },fontSize=12.sp,lineHeight=18.sp,
            color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

internal fun formatApplyProgress(progress: ApplyProgress): String =
    if (progress.total > 0) "${progress.stage} · ${progress.current}/${progress.total}" else progress.stage

@Composable internal fun SystemListRefresh(
    refreshing: Boolean, onRefresh: () -> Unit, topInset: Dp, refreshLabel: String, content: @Composable () -> Unit
) {
    top.yukonga.miuix.kmp.basic.PullToRefresh(isRefreshing=refreshing,onRefresh=onRefresh,
        modifier=Modifier.fillMaxSize().semantics {
            customActions=listOf(CustomAccessibilityAction(refreshLabel) {onRefresh();true})
        },contentPadding=PaddingValues(top=topInset),
        refreshTexts=listOf("下拉重新整理","放開以重新整理","正在重新整理…","已更新"),content=content)
}

@Composable internal fun SystemDownloadEntry(entry: TranslationEntry,action: @Composable ()->Unit) {
    SystemCard(insideMargin=PaddingValues(18.dp)) {
        Text(entry.name,style=MiuixTheme.textStyles.title2)
        Spacer(Modifier.height(4.dp))
        Text(validPackVersion(entry.version)?.let(::packVersionLabel) ?: "版本暫無資料",
            fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Spacer(Modifier.height(6.dp))
        Text(entry.description,color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Spacer(Modifier.height(12.dp))
        action()
    }
}

@Composable internal fun SystemActiveConversion(script: String,enabled: Boolean,onConversion: (TextConversion)->Unit) {
    SystemDropdownPreference(title="繁簡轉換",enabled=enabled,
        items=TranslationRepository.CONVERSIONS.map {it.label.removePrefix("轉為")},
        selectedIndex=if(script=="簡體") 1 else 0,
        onSelectedIndexChange={index ->TranslationRepository.CONVERSIONS.getOrNull(index)?.let(onConversion)})
}

@Composable internal fun SystemDeletePackIcon(enabled: Boolean,onClick: ()->Unit) {
    Box(Modifier.size(48.dp).alpha(if(enabled) 1f else .4f).clip(CircleShape).clickable(enabled=enabled,role=Role.Button,onClick=onClick).semantics {contentDescription="刪除漢化包"},contentAlignment=Alignment.Center) {
        top.yukonga.miuix.kmp.basic.Icon(AppSymbols.Delete,"刪除漢化包",Modifier.size(24.dp),
            tint=MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable internal fun SystemPackDeleteActions(selecting: Boolean,busy: Boolean,hasPacks: Boolean,hasSelection: Boolean,allSelected: Boolean,
    enter: ()->Unit,selectAll: ()->Unit,confirm: ()->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        if(selecting) SystemTextButton(if(allSelected) "取消全選" else "全選",selectAll,enabled=!busy && hasPacks)
        Box(Modifier.size(48.dp).clip(CircleShape).clickable(enabled=!busy && if(selecting) hasSelection else hasPacks,role=Role.Button,
            onClick=if(selecting) confirm else enter).semantics {contentDescription=if(selecting) "刪除已選漢化包" else "批量刪除漢化包"},Alignment.Center) {
            Icon(AppSymbols.Delete,null,Modifier.size(24.dp),tint=MiuixTheme.colorScheme.onSurface.copy(alpha=if(busy || !hasPacks || selecting && !hasSelection) .38f else 1f))
        }
    }
}

@Composable internal fun SystemDownloadedPackCard(name: String, version: String?, applied: Boolean, checked: Boolean = false,
    enabled: Boolean = true, batchMode: Boolean = false, onToggle: () -> Unit = {}, onApply: (() -> Unit)? = null,
    workProgress: ApplyProgress? = null) {
    SystemCard(insideMargin=PaddingValues(18.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name,fontSize=18.sp,lineHeight=26.sp)
                Text(packVersionLabel(version),Modifier.padding(top=5.dp),fontSize=13.sp,lineHeight=20.sp,
                    color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
            if (batchMode) Box(Modifier.size(48.dp).alpha(if(enabled) 1f else .38f).clip(CircleShape)
                .semantics { contentDescription = "選取 $name" }
                .toggleable(checked, enabled, role = Role.Checkbox, onValueChange = { onToggle() }), Alignment.Center) {
                Checkbox(checked, null, Modifier.clearAndSetSemantics {}, enabled = enabled)
            } else if (workProgress != null) {
                Spacer(Modifier.width(12.dp))
                SystemStatusLabel("正在套用", loading = true)
            } else if (applied) {
                Spacer(Modifier.width(12.dp))
                SystemStatusLabel("已套用", positive = true)
            }
        }
        if (!batchMode && (!applied || workProgress != null) && onApply != null) {
            Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                SystemProgressActionButton(
                    text = workProgress?.let(::formatApplyProgress) ?: "套用此版本",
                    progress = workProgress?.fraction,
                    busy = workProgress != null,
                    enabled = enabled,
                    onClick = onApply
                )
            }
        }
    }
}


@Composable internal fun SystemUpdateCard(version: String,channel: String,status: String,healthy: Boolean,
    enabled: Boolean,onChannel: (String)->Unit,content: @Composable ColumnScope.()->Unit={}) {
    var open by remember {mutableStateOf(false)}
    val view=LocalView.current
    SystemCard(insideMargin=PaddingValues(20.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) {
            androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_launcher),null,
                Modifier.size(50.dp).clip(RoundedCornerShape(13.dp)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("LCPatch",fontSize=21.sp,lineHeight=28.sp)
                Text(version,fontSize=12.sp,lineHeight=20.sp,color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
            Box {
                Row(Modifier.heightIn(min=48.dp).offset(y=(-10).dp).clip(RoundedCornerShape(8.dp))
                    .alpha(if(enabled) 1f else .4f).clickable(enabled=enabled,role=Role.Button) {view.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK);open=true}
                    .semantics {contentDescription="更新渠道";stateDescription=if(channel=="beta") "測試版" else "正式版"},
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(if(channel=="beta") "測試版" else "正式版",fontSize=14.sp,lineHeight=20.sp,color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    Spacer(Modifier.width(6.dp))
                    val ink=MiuixTheme.colorScheme.onSurfaceVariantSummary
                    Box(Modifier.size(16.dp).drawBehind {
                        val path=Path().apply {moveTo(size.width*.25f,size.height*.32f);lineTo(size.width*.5f,size.height*.1f);lineTo(size.width*.75f,size.height*.32f)
                            moveTo(size.width*.25f,size.height*.68f);lineTo(size.width*.5f,size.height*.9f);lineTo(size.width*.75f,size.height*.68f)}
                        drawPath(path,ink,style=androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx(),cap=StrokeCap.Round))
                    })
                }
                PageDropdown(open, { open = false }) {
                    DropdownEntry(listOf(
                        DropdownItem("正式版", enabled = enabled, selected = channel != "beta", onClick = { onChannel("stable") }),
                        DropdownItem("測試版", enabled = enabled, selected = channel == "beta", onClick = { onChannel("beta") })
                    ))
                }
            }
        }
        Text(status,Modifier.padding(top=22.dp),fontSize=14.sp,lineHeight=22.sp,
            color=if(healthy) Color(if(LocalSystemUiDark.current) 0xFF81B5A4 else 0xFF287D61) else MiuixTheme.colorScheme.onSurfaceVariantSummary)
        content()
    }
}
