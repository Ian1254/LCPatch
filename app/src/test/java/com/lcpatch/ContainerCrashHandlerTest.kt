package com.lcpatch

import org.junit.Assert.*
import org.junit.Test

class ContainerCrashHandlerTest {
    @Test fun recordsOriginalErrorBeforeDelegating() {
        val order = mutableListOf<String>()
        val failure = IllegalStateException("bindApplication failed")
        val thread = Thread.currentThread()
        val handler = ContainerCrashHandler({ actualThread, actualError ->
            assertSame(thread, actualThread); assertSame(failure, actualError); order += "record"
        }, Thread.UncaughtExceptionHandler { actualThread, actualError ->
            assertSame(thread, actualThread); assertSame(failure, actualError); order += "delegate"
        })
        handler.uncaughtException(thread, failure)
        assertEquals(listOf("record", "delegate"), order)
    }

    @Test fun loggerFailureCannotPreventOriginalHandler() {
        val original = IllegalStateException("guest failure")
        var delegated: Throwable? = null
        val handler = ContainerCrashHandler({ _, _ -> error("log provider unavailable") },
            Thread.UncaughtExceptionHandler { _, error -> delegated = error })
        assertThrows(IllegalStateException::class.java) { handler.uncaughtException(Thread.currentThread(), original) }
        assertSame(original, delegated)
    }
}
