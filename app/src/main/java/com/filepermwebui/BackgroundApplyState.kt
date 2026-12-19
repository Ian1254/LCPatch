package com.lcpatch

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

internal data class BackgroundApplySnapshot(
    val busy: Boolean = false,
    val packPath: String? = null,
    val progress: ApplyProgress? = null,
    val result: String? = null,
    val failed: Boolean = false,
    val revision: Long = 0,
    val launchRequest: CompletableFuture<Boolean>? = null
)

/** Shared by the foreground service and every Activity instance. */
internal object BackgroundApplyState {
    private val mutable = MutableStateFlow(BackgroundApplySnapshot())
    val state = mutable.asStateFlow()

    fun begin(path: String): Boolean {
        while (true) {
            val old = mutable.value
            if (old.busy) return false
            if (mutable.compareAndSet(old, BackgroundApplySnapshot(true, path,
                    ApplyProgress("正在準備漢化文件", 0, 0), revision = old.revision))) return true
        }
    }

    fun progress(value: ApplyProgress) { mutable.update { it.copy(progress = value) } }
    /** Called from the storage service's Binder callback, never on the UI thread. */
    fun requestLaunch(): Boolean {
        val request = CompletableFuture<Boolean>()
        mutable.update { it.copy(launchRequest = request, progress = ApplyProgress("等待遊戲更新語言檔", 0, 0)) }
        return try { request.get(12, TimeUnit.SECONDS) } catch (_: Exception) { false }
        finally {
            request.complete(false)
            mutable.update { if (it.launchRequest === request) it.copy(launchRequest = null) else it }
        }
    }

    fun finish(message: String, failed: Boolean) {
        mutable.value.launchRequest?.complete(false)
        mutable.update { it.copy(busy = false, result = message, failed = failed, revision = it.revision + 1, launchRequest = null) }
    }
}
