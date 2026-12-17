package com.lcpatch

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LimbusPresenceTest {
    @Test fun doesNotShareAnUnsuccessfulLaunch() = runBlocking {
        var attempts = 0
        watchLimbus({ attempts++; 0 }, wait = {}) { fail("No game process") }
        assertEquals(15, attempts)
    }

    @Test fun onlySharesOneSessionEvenWhenThePidChanges() = runBlocking {
        val pids = listOf(0, 1234, 1234, 5678).iterator()
        val events = mutableListOf<String>()
        watchLimbus({ pids.next() }, { events.add(it.toString()) }) { events.add("start") }
        assertEquals(listOf("1000", "1000", "start", "15000", "15000"), events)
    }

    @Test fun stopsWhenTheGameCloses() = runBlocking {
        val pids = listOf(234, 0).iterator()
        var count = 0
        watchLimbus({ pids.next() }, {}) { count++ }
        assertEquals(1, count)
        assertFalse(pids.hasNext())
    }
}
