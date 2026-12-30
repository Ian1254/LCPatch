package com.lcpatch

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import top.yukonga.miuix.kmp.theme.MiuixTheme

// Only the menu needs a pictogram. Selection, focus and dismissal belong to Miuix.
@Composable internal fun ThemePreview(index: Int, modifier: Modifier) {
    val ink = MiuixTheme.colorScheme.onSurface
    Canvas(modifier) {
        val r = size.minDimension * .39f
        drawCircle(Color.White, r)
        if (index == 2) drawCircle(Color(0xFF252529), r)
        if (index == 0) clipRect(left = center.x) { drawCircle(Color(0xFF252529), r) }
        drawCircle(ink, r, style = Stroke(r * .13f))
    }
}

@Composable internal fun BarPreview(floating: Boolean, modifier: Modifier) {
    val ink = MiuixTheme.colorScheme.onSurface
    Canvas(modifier) {
        val u = size.minDimension / 24f
        drawRoundRect(ink, Offset(2*u, 3*u), Size(20*u, 18*u), CornerRadius(4*u), style = Stroke(1.4f*u))
        if (floating) drawRoundRect(ink, Offset(6*u, 14*u), Size(12*u, 4*u), CornerRadius(2*u))
        else drawRoundRect(ink, Offset(2*u, 16*u), Size(20*u, 5*u), CornerRadius(2*u))
    }
}
