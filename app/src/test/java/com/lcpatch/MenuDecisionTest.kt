package com.lcpatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuDecisionTest {
    @Test fun firstDecisionIsDeliveredOnceAfterExit() {
        for (first in listOf("cancel", "confirm")) {
            val decision = ModalDecision()
            val actions = mutableListOf<String>()
            decision.finish() // A host may report its initial hidden state.
            assertTrue(decision.shown)
            decision.choose { actions.add(first) }
            decision.choose { actions.add("late click") }
            assertFalse(decision.shown)
            assertTrue(actions.isEmpty())
            decision.finish()
            decision.finish()
            assertEquals(listOf(first), actions)
        }
    }

    @Test fun exportIsAParentAndClearStaysSeparate() {
        val calls = mutableListOf<String>()
        fun menu(busy: Boolean) = logMenuEntry(busy, { calls.add("share") }, { calls.add("save") }, { calls.add("clear") }).items
        val (export, clear) = menu(false)
        assertNull(export.onClick)
        val children = checkNotNull(export.children)
        assertEquals(listOf("分享診斷文件", "儲存診斷文件"), children.map { it.text })
        children.forEach { checkNotNull(it.onClick).invoke() }
        assertEquals(listOf("share", "save"), calls)
        checkNotNull(clear.onClick).invoke()
        assertEquals(listOf("share", "save", "clear"), calls)
        assertTrue(menu(true).all { !it.enabled && it.children.orEmpty().none { child -> child.enabled } })
    }
}
