package com.lcpatch

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.progressiveBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** Compatibility renderer for devices without runtime shaders or when requested. */
@Composable
private fun HazeExperimentalTopBlur(state: HazeState, height: Dp) {
    val surface = MiuixTheme.colorScheme.surface
    val style = remember {
        HazeBlurStyle {
            blurRadius(24.dp)
            progressive(HazeProgressive.verticalGradient(
                startIntensity = 1f,
                endIntensity = 0f
            ))
        }
    }
    Box(Modifier.fillMaxWidth().height(height)) {
        Box(
            Modifier
                .matchParentSize()
                .hazeBlur(
                    input = HazeInput.Sources(state),
                    style = style
                )
        )
        // A very light surface tint keeps title contrast while allowing
        // the underlying captured page to remain visible through the blur.
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to surface.copy(alpha = 0.76f),
                    1f to surface.copy(alpha = 0.12f)
                )
            )
        )
    }
}

/** Shared, live backdrop source for page content and all glass chrome. */
@Composable
internal fun rememberBarBackdrop(): LayerBackdrop? {
    if (!isRuntimeShaderSupported()) return null
    return rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
}

@Composable
private fun BarGlass(backdrop: Backdrop, modifier: Modifier, tint: Float) {
    val surface = MiuixTheme.colorScheme.surface
    Box(modifier.drawBackdrop(
        backdrop = backdrop,
        shape = { androidx.compose.ui.graphics.RectangleShape },
        effects = { progressiveBlur(32.dp.toPx(), gradient = ProgressiveBlur.Top) },
        progressiveGradient = ProgressiveBlur.Top
    ).background(Brush.verticalGradient(listOf(surface.copy(alpha = tint), surface.copy(alpha = 0f)))))
}

/**
 * Fixed small-title top bar. Blur and foreground are deliberately separate layers.
 * [pagePosition] comes from PagerState, so title motion starts and ends with the page.
 */
@Composable
internal fun TopLevelProgressiveBar(
    backdrop: Backdrop?,
    hazeState: HazeState? = null,
    pageTitles: List<String>,
    pagePosition: Float,
    collapseFraction: Float = 1f,
    scrolled: Boolean = false,
    actions: @Composable () -> Unit = {}
) {
    val hyper = true
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val titleLine = if (hyper) 32.sp else (42f-10f*collapseFraction.coerceIn(0f,1f)).sp
    val barHeight = statusInset + maxOf(56.dp, with(LocalDensity.current) { titleLine.toDp() } + 16.dp)
    val surface = MiuixTheme.colorScheme.surface

    Box(Modifier.fillMaxWidth().height(barHeight)) {
        if (hazeState != null) {
            HazeExperimentalTopBlur(hazeState, barHeight)
        } else if (backdrop != null) {
            BarGlass(backdrop, Modifier.matchParentSize(), .42f)
        } else {
            Box(Modifier.fillMaxWidth().height(barHeight).background(surface))
        }

        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().height(barHeight).drawWithCache {
                // Keep text behind the title illegible. Fade only below the glyphs,
                // not across the full height of the status and title bars.
                val extent = Size(size.width, size.height + GlassTopAppBarDefaults.BandOverhang.toPx())
                val mask = Brush.verticalGradient(
                    0f to surface.copy(alpha = .96f), .32f to surface.copy(alpha = .82f),
                    .72f to surface.copy(alpha = .22f), 1f to surface.copy(alpha = 0f),
                    startY = size.height - 14.dp.toPx(), endY = extent.height
                )
                onDrawBehind { drawRect(mask, size = extent) }
            }.padding(top=statusInset,start=systemPageGutter() + CardInset,end=systemPageGutter()),
            verticalAlignment=Alignment.CenterVertically
        ) {
            Box(Modifier.weight(1f).height(barHeight-statusInset),contentAlignment=Alignment.CenterStart) {
                val density=LocalDensity.current
                pageTitles.forEachIndexed { index,title ->
                    val delta=index-pagePosition
                    if(abs(delta)<1.15f) Text(title,
                        Modifier.offset {IntOffset((delta*with(density) {120.dp.toPx()}).roundToInt(),0)}
                            .graphicsLayer {alpha=(1f-abs(delta)).coerceIn(0f,1f)},
                        color=MiuixTheme.colorScheme.onSurface,fontSize=26.sp,lineHeight=titleLine,fontWeight=FontWeight.Bold)
                }
            }
            Box(contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalActionScrolled provides scrolled) { actions() }
            }
        }
    }
}

/** Inner-page top bar backdrop; the supplied UI is always above the blur layer. */
@Composable
internal fun TintedBar(
    backdrop: Backdrop?,
    hazeState: HazeState? = null,
    content: @Composable () -> Unit
) {
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barHeight = statusInset + 56.dp
    val surface = MiuixTheme.colorScheme.surface
    Box {
        if (hazeState != null) {
            HazeExperimentalTopBlur(hazeState, barHeight)
        } else if (backdrop != null) {
            BarGlass(backdrop, Modifier.matchParentSize(), .18f)
        } else {
            Box(Modifier.matchParentSize().background(surface))
        }
        content()
    }
}
