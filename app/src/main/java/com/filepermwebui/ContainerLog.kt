package com.lcpatch

import android.app.Application
import android.content.Context
import android.os.Process
import android.util.Log

/** Diagnostic failures must never replace the operation's original result or crash. */
internal object ContainerLog {
    fun event(context: Context, level: String, code: String, message: String) {
        val process = "${Application.getProcessName()} pid=${Process.myPid()}"
        Log.println(if (level == "ERROR") Log.ERROR else Log.INFO, "LCPatchContainer", "$code $process $message")
        try { LogRepository.append(context, level, code, message.take(24000), process) }
        catch (error: Throwable) { Log.e("LCPatchContainer", "Unable to persist $code", error) }
    }
}

internal class ContainerCrashHandler(
    private val record: (Thread, Throwable) -> Unit,
    private val delegate: Thread.UncaughtExceptionHandler
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(thread: Thread, error: Throwable) {
        try { record(thread, error) } finally { delegate.uncaughtException(thread, error) }
    }
}
