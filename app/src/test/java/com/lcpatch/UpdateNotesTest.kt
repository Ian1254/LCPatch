package com.lcpatch

import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNotesTest {
    @Test fun headingsAndMultipleBoldRangesKeepParagraphs() {
        val body = updateNotesText("### 漢化包與操作\r\n\r\n- 在**概觀**點選**漢化包**。")
        assertEquals("漢化包與操作\n\n- 在概觀點選漢化包。", body.text)
        assertEquals(listOf("漢化包與操作", "概觀", "漢化包"), body.spanStyles.map {
            assertEquals(FontWeight.Bold, it.item.fontWeight)
            body.text.substring(it.start, it.end)
        })
    }

    @Test fun codeAndUnclosedMarkersAreNotEmphasized() {
        val body = updateNotesText("`**原文**`\n- **未結束\n下一行")
        assertEquals("**原文**\n- **未結束\n下一行", body.text)
        assertTrue(body.spanStyles.isEmpty())
    }
}
