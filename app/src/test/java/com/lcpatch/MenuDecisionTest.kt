package com.lcpatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MenuDecisionTest {
    @Test fun firstDecisionIsCommittedOnceWithoutWaitingForExit() {
        for (first in listOf("cancel", "confirm")) {
            val decision = ModalDecision()
            val actions = mutableListOf<String>()
            assertTrue(decision.shown)
            decision.choose {
                actions.add(first)
                decision.choose { actions.add("reentrant click") }
            }
            assertEquals(listOf(first), actions)
            decision.choose { actions.add("late click") }
            assertFalse(decision.shown)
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
