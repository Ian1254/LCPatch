package com.lcpatch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ThemeOptions = listOf("system" to "跟隨系統", "light" to "淺色", "dark" to "深色")
private val NavigationOptions = listOf("standard" to "標準底欄", "floating" to "懸浮底欄")

@Composable
internal fun AppearanceOptions(
    themeMode: String,
    onThemeMode: (String) -> Unit,
    navigationStyle: String,
    onNavigationStyle: (String) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(start = CardInset, end = CardInset, top = PageGap),
        verticalArrangement = Arrangement.spacedBy(PageGap)) {
        AppearanceGroup("深淺模式", ThemeOptions, themeMode, onThemeMode) { ThemePreview(it) }
        AppearanceGroup("底欄樣式", NavigationOptions, navigationStyle, onNavigationStyle) {
            NavigationPreview(floating = it == "floating")
        }
        Spacer(Modifier.fillMaxWidth().height(.5.dp).background(MiuixTheme.colorScheme.dividerLine))
    }
}

@Composable
private fun AppearanceGroup(
    title: String,
    options: List<Pair<String, String>>,
    value: String,
    onSelect: (String) -> Unit,
    preview: @Composable (String) -> Unit
) {
    val colors = MiuixTheme.colorScheme
    val palette = systemSurfacePalette()
    val shape = RoundedCornerShape(top.yukonga.miuix.kmp.basic.ButtonDefaults.CornerRadius)
    val current = options.firstOrNull { it.first == value } ?: options.first()
    Text(title, Modifier.semantics { heading() }, fontSize = 16.sp, lineHeight = 22.sp, color = colors.onSurface)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Measure four characters at the actual label size (font scaling may be nonlinear).
        val needsRoom = options.size == 3 && (maxWidth - 16.dp) / 3 < with(LocalDensity.current) { 14.sp.toDp() * 4 + 10.dp }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, label) ->
                val selected = current.first == id
                val weight = if (needsRoom && id == "system") 1.32f else 1f
                Box(Modifier.weight(weight).fillMaxHeight().clip(shape)
                    .background(if (selected) palette.selected else colors.surface)
                    .border(if (selected) 2.dp else 1.dp, if (selected) palette.actionInk else colors.dividerLine, shape)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(id) })) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        preview(id)
                        Text(label, fontSize = 14.sp, lineHeight = 20.sp, textAlign = TextAlign.Center, color = colors.onSurface)
                    }
                    if (selected) {
                        Canvas(Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp)) {
                            drawCircle(palette.actionInk)
                            val bend = Offset(size.width * .44f, size.height * .67f)
                            drawLine(palette.menu, Offset(size.width * .26f, center.y), bend, 2.dp.toPx(), StrokeCap.Round)
                            drawLine(palette.menu, bend, Offset(size.width * .75f, size.height * .34f), 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreview(mode: String) {
    val shape = RoundedCornerShape(7.dp)
    val outline = MiuixTheme.colorScheme.onSurface.copy(alpha = .48f)
    val accent = MiuixTheme.colorScheme.primary
    Canvas(Modifier.size(32.dp, 48.dp).clip(shape).border(1.dp, outline, shape)) {
        if (mode != "dark") drawThemeScreen(Color.White, Color.Black, accent)
        if (mode != "light") clipRect(left = if (mode == "system") center.x else 0f) {
            drawThemeScreen(Color.Black, Color.White, accent)
        }
    }
}

private fun DrawScope.drawThemeScreen(surface: Color, ink: Color, accent: Color) {
    val w = size.width
    val h = size.height
    drawRect(surface)
    drawRect(ink.copy(alpha = .09f))
    drawCircle(ink, 1.dp.toPx(), Offset(center.x, h * .09f))
    drawRoundRect(ink.copy(alpha = .82f), Offset(w * .14f, h * .2f), Size(w * .42f, h * .06f), CornerRadius(2.dp.toPx()))
    repeat(2) { index ->
        val y = h * (.43f + index * .24f)
        drawRoundRect(surface, Offset(w * .1f, y - h * .1f), Size(w * .8f, h * .2f), CornerRadius(3.dp.toPx()))
        drawCircle(if (index == 0) accent else ink.copy(alpha = .4f), w * .075f, Offset(w * .25f, y))
        drawLine(ink.copy(alpha = .52f), Offset(w * .42f, y), Offset(w * .75f, y), 2.dp.toPx(), StrokeCap.Round)
    }
    drawLine(ink, Offset(w * .36f, h * .9f), Offset(w * .64f, h * .9f), 1.5.dp.toPx(), StrokeCap.Round)
}

@Composable
private fun NavigationPreview(floating: Boolean) {
    // Zoom in on the lower screen so the gap beneath the floating bar stays visible.
    val shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp, topStart = 3.dp, topEnd = 3.dp)
    val ink = MiuixTheme.colorScheme.onSurface
    val paper = systemSurfacePalette().menu
    Canvas(Modifier.padding(horizontal = 18.dp).size(84.dp, 48.dp).clip(shape).border(1.dp, ink.copy(alpha = .48f), shape)) {
        val w = size.width
        val h = size.height
        drawRect(paper)
        drawRoundRect(ink.copy(alpha = .12f), Offset(w * .08f, h * .12f), Size(w * .84f, h * .32f), CornerRadius(4.dp.toPx()))
        drawCircle(ink.copy(alpha = .54f), 3.dp.toPx(), Offset(w * .18f, h * .28f))
        drawLine(ink.copy(alpha = .4f), Offset(w * .29f, h * .28f), Offset(w * .65f, h * .28f), 2.dp.toPx(), StrokeCap.Round)

        val inset = if (floating) w * .11f else 0f
        val top = h * .55f
        val barHeight = h * (if (floating) .33f else .45f)
        val barWidth = w - inset * 2
        drawRoundRect(ink.copy(alpha = .82f), Offset(inset, top), Size(barWidth, barHeight),
            CornerRadius(if (floating) barHeight / 2 else 0f))
        repeat(3) { i ->
            val position = Offset(inset + barWidth * (i + .5f) / 3, top + barHeight / 2)
            if (i == 0) drawCircle(paper.copy(alpha = .25f), 6.dp.toPx(), position)
            drawCircle(paper, 2.5.dp.toPx(), position)
        }
    }
}
