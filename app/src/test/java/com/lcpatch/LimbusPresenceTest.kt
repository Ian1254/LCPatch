package com.lcpatch

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class LimbusPresenceTest {
    private class Rpc(var status: Int = 1) : PresenceRpc {
        var starts = 0
        var polls = 0
        var clears = 0
        override fun publish(id: Long): Boolean {
            assertEquals(42L, id)
            starts++
            return true
        }
        override fun poll(): Int { polls++; return status }
        override fun clear() { clears++ }
    }

    @Test fun doesNotShareAnUnsuccessfulLaunch() = runBlocking {
        val rpc = Rpc()
        var attempts = 0
        watchLimbus(rpc, 42, { attempts++; 0 }) {}
        assertEquals(15, attempts)
        assertEquals(0, rpc.starts)
        assertEquals(0, rpc.clears)
    }

    @Test fun onlySharesOneSessionEvenWhenThePidChanges() = runBlocking {
        val pids = listOf(0, 1234, 1234, 5678).iterator()
        val rpc = Rpc()
        var elapsed = 0L
        watchLimbus(rpc, 42, { pids.next() }) { elapsed += it }
        assertTrue(elapsed in 32000L..33000L)
        assertTrue(rpc.polls >= 30)
        assertEquals(1, rpc.starts)
        assertEquals(1, rpc.clears)
    }

    @Test fun stopsWhenTheGameCloses() = runBlocking {
        val pids = listOf(234, 0).iterator()
        val rpc = Rpc(0)
        watchLimbus(rpc, 42, { pids.next() }) { if (rpc.polls == 4) rpc.status = 1 }
        assertEquals(1, rpc.starts)
        assertEquals(1, rpc.clears)
        assertFalse(pids.hasNext())
    }

    @Test fun rejectionAndTimeoutReleaseTheClient() = runBlocking {
        for (status in listOf(-1, 0)) {
            val rpc = Rpc(status)
            val result = runCatching { watchLimbus(rpc, 42, { 234 }) {} }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            assertEquals(if (status == 0) 150 else 1, rpc.polls)
            assertEquals(1, rpc.clears)
        }
    }

    @Test fun cancellationAndLostConnectionClearAnActiveSession() = runBlocking {
        for (cancel in listOf(true, false)) {
            val rpc = Rpc()
            val result = runCatching {
                watchLimbus(rpc, 42, { 234 }) {
                    if (rpc.polls == 2) {
                        if (cancel) throw CancellationException()
                        rpc.status = -1
                    }
                }
            }
            assertTrue(result.isFailure)
            assertEquals(cancel, result.exceptionOrNull() is CancellationException)
            assertEquals(1, rpc.clears)
        }
    }
}
