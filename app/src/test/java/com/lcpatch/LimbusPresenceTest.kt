package com.lcpatch

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class LimbusPresenceTest {
    private class Rpc(var status: Int = 1, val published: Boolean = true) : PresenceRpc {
        var starts = 0
        var polls = 0
        var clears = 0
        override fun publish(id: Long): Boolean {
            assertEquals(42L, id)
            starts++
            return published
        }
        override fun poll(): Int { polls++; return status }
        override fun clear() { clears++ }
    }

    @Test fun prerequisitesOverrideAnyPreviousSession() {
        val accepted = PresenceStatus.ACCEPTED
        assertEquals("此版本未包含 Discord SDK", presenceSummary(false, false, false, accepted))
        assertEquals("此版本未包含 Discord SDK", presenceSummary(false, true, true, accepted))
        assertTrue(presenceSummary(true, false, true, accepted).contains("未安裝"))
        assertTrue(presenceSummary(true, true, false, accepted).contains("Limbus Company 與遊玩時間"))
    }

    @Test fun summariesDistinguishWaitingForLaunchFromAnAcceptedShare() {
        fun summary(status: PresenceStatus) = presenceSummary(true, true, true, status)
        assertTrue(summary(PresenceStatus.IDLE).contains("從 LCPatch 啟動遊戲"))
        assertTrue(summary(PresenceStatus.WAITING_FOR_GAME).contains("等候遊戲啟動"))
        assertTrue(summary(PresenceStatus.CONNECTING).contains("正在連線"))
        assertTrue(summary(PresenceStatus.ACCEPTED).contains("已接受"))
        assertTrue(summary(PresenceStatus.GAME_TIMEOUT).contains("未偵測到遊戲"))
        assertTrue(summary(PresenceStatus.TIMED_OUT).contains("逾時"))
        assertTrue(summary(PresenceStatus.FAILED).contains("失敗"))
        assertTrue(summary(PresenceStatus.STOPPED).contains("已停止"))
    }

    @Test fun doesNotShareAnUnsuccessfulLaunch() = runBlocking {
        val rpc = Rpc()
        var attempts = 0
        val end = watchLimbus(rpc, 42, { attempts++; 0 }) {}
        assertEquals(PresenceStatus.GAME_TIMEOUT, end)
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
        val sessions = PresenceSessions()
        assertEquals(PresenceStatus.IDLE, sessions.status.value)
        val id = sessions.begin()
        val changes = mutableListOf<Pair<Int, PresenceStatus>>()
        sessions.monitor(id) {
            watchLimbus(rpc, 42, { pids.next() }, report = {
                changes += rpc.polls to it
                sessions.report(id, it)
            }) {
                if (rpc.starts == 0) assertEquals(PresenceStatus.WAITING_FOR_GAME, sessions.status.value)
                else if (rpc.polls <= 4) assertEquals(PresenceStatus.CONNECTING, sessions.status.value)
                else assertEquals(PresenceStatus.ACCEPTED, sessions.status.value)
                if (rpc.polls == 4) rpc.status = 1
            }
        }
        assertEquals(listOf(0 to PresenceStatus.CONNECTING, 5 to PresenceStatus.ACCEPTED), changes)
        sessions.report(id, PresenceStatus.ACCEPTED)
        assertEquals(PresenceStatus.STOPPED, sessions.status.value)
        assertEquals(1, rpc.starts)
        assertEquals(1, rpc.clears)
        assertFalse(pids.hasNext())
    }

    @Test fun rejectionAndTimeoutReleaseTheClient() = runBlocking {
        for (status in listOf(-1, 0)) {
            val rpc = Rpc(status)
            val sessions = PresenceSessions()
            val id = sessions.begin()
            val result = runCatching {
                sessions.monitor(id) {
                    watchLimbus(rpc, 42, { 234 }, report = {
                        assertEquals(PresenceStatus.CONNECTING, it)
                        sessions.report(id, it)
                    }) {}
                }
            }
            assertTrue(result.exceptionOrNull() is IllegalStateException)
            assertEquals(if (status == 0) PresenceStatus.TIMED_OUT else PresenceStatus.FAILED, sessions.status.value)
            assertEquals(if (status == 0) 150 else 1, rpc.polls)
            assertEquals(1, rpc.clears)
        }
    }

    @Test fun publishFailureDoesNotPretendToBeConnected() = runBlocking {
        val sessions = PresenceSessions()
        val id = sessions.begin()
        val rpc = Rpc(published = false)
        val result = runCatching {
            sessions.monitor(id) {
                watchLimbus(rpc, 42, { 234 }, report = { sessions.report(id, it) }) {}
            }
        }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals(0, rpc.polls)
        assertEquals(PresenceStatus.FAILED, sessions.status.value)
    }

    @Test fun cancellationAndLostConnectionClearAnActiveSession() = runBlocking {
        for (cancel in listOf(true, false)) {
            val rpc = Rpc()
            val sessions = PresenceSessions()
            val id = sessions.begin()
            val result = runCatching {
                sessions.monitor(id) {
                    watchLimbus(rpc, 42, { 234 }, report = { sessions.report(id, it) }) {
                        if (rpc.polls == 2) {
                            assertEquals(PresenceStatus.ACCEPTED, sessions.status.value)
                            if (cancel) throw CancellationException()
                            rpc.status = -1
                        }
                    }
                }
            }
            assertTrue(result.isFailure)
            assertEquals(cancel, result.exceptionOrNull() is CancellationException)
            assertEquals(if (cancel) PresenceStatus.STOPPED else PresenceStatus.FAILED, sessions.status.value)
            assertEquals(1, rpc.clears)
        }
    }

    @Test fun setupTimeoutIsNotAUserCancellation() = runBlocking {
        val sessions = PresenceSessions()
        val id = sessions.begin()
        val result = runCatching {
            sessions.monitor(id) { withTimeout(0L) { PresenceStatus.STOPPED } }
        }
        assertTrue(result.exceptionOrNull() is CancellationException)
        assertEquals(PresenceStatus.TIMED_OUT, sessions.status.value)
    }

    @Test(timeout = 5_000L) fun restartWaitsForCleanupAndIgnoresLateReports() = runBlocking {
        val sessions = PresenceSessions()
        val old = sessions.begin()
        val rpc = Rpc()
        val previous = launch(start = CoroutineStart.UNDISPATCHED) {
            sessions.monitor(old) {
                watchLimbus(rpc, 42, { 234 }, report = { sessions.report(old, it) }) {
                    if (rpc.polls > 0) awaitCancellation()
                }
            }
        }
        assertEquals(PresenceStatus.ACCEPTED, sessions.status.value)
        val current = sessions.begin()
        val started = CompletableDeferred<Unit>()
        val next = launch(start = CoroutineStart.UNDISPATCHED) {
            sessions.monitor(current) {
                assertEquals(1, rpc.clears)
                started.complete(Unit)
                awaitCancellation()
            }
        }
        assertFalse(started.isCompleted)
        previous.cancelAndJoin()
        started.await()
        sessions.report(old, PresenceStatus.ACCEPTED)
        assertEquals(PresenceStatus.WAITING_FOR_GAME, sessions.status.value)
        sessions.stop()
        sessions.report(current, PresenceStatus.ACCEPTED)
        next.cancelAndJoin()
        sessions.monitor(current) { error("Stopped session must not restart") }
        assertEquals(PresenceStatus.STOPPED, sessions.status.value)
    }
}
