package com.lcpatch

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text

@Composable internal fun UpdateNotesEntry(notes: String) {
    if (notes.isNotBlank()) SystemSecondaryEntry("更新說明") {
        Text(remember(notes) { updateNotesText(notes) }, fontSize = 14.sp, lineHeight = 22.sp)
    }
}

// Render only the emphasis used in the release body. Never interpret remote HTML or links.
private val headingPrefix = Regex("^#{1,6}\\s+")
private val strongOrCode = Regex("`([^`]+)`|\\*\\*(.+?)\\*\\*")
private val bold = SpanStyle(fontWeight = FontWeight.Bold)

internal fun updateNotesText(notes: String): AnnotatedString = buildAnnotatedString {
    notes.lineSequence().forEachIndexed { index, line ->
        if (index > 0) append('\n')
        val heading = headingPrefix.find(line)
        if (heading != null) pushStyle(bold)
        var start = heading?.value?.length ?: 0
        for (match in strongOrCode.findAll(line, start)) {
            append(line.substring(start, match.range.first))
            val code = match.groups[1]
            if (code != null) append(code.value)
            else withStyle(bold) { append(match.groupValues[2]) }
            start = match.range.last + 1
        }
        append(line.substring(start))
        if (heading != null) pop()
    }
}
