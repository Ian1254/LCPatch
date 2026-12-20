package com.lcpatch

import android.os.ParcelFileDescriptor
import androidx.annotation.Keep
import java.io.File
import java.util.concurrent.TimeUnit

/** Shizuku constructs this Binder in a shell process; no general shell execution is exposed. */
@Keep
class NativeStorageService : INativeStorageService.Stub() {
    private fun currentUser(): Int {
        val process = ProcessBuilder("am", "get-current-user").redirectErrorStream(true).start()
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            error("無法取得目前 Android 使用者")
        }
        val user = process.inputStream.bufferedReader().use { it.readText().trim().toIntOrNull() }
        require(process.exitValue() == 0 && user != null && user >= 0) { "無法確認儲存空間" }
        return user
    }

    @Synchronized override fun apply(
        archive: ParcelFileDescriptor,
        language: String,
        launchGame: Boolean,
        callback: INativeProgressCallback
    ): String = try {
        require(language in setOf("jp", "kr"))
        ParcelFileDescriptor.AutoCloseInputStream(archive).use { input ->
            val user = currentUser()
            val installer = NativeFileInstaller(File("/storage/emulated/$user/Android/data/com.ProjectMoon.LimbusCompany/files/Assets/Resources_moved/Localize"))
            val handoff = if (launchGame && automaticHandoff(language, android.os.Build.VERSION.SDK_INT)) {
                GameTaskHandoff.stellar(user) { callback.canSwitchTasks() }
            } else null
            val start = if (launchGame) ({ handoff?.launch(callback::onGameLaunchReady) ?: callback.onGameLaunchReady() }) else null
            installer.applyOverlay(input, language, start, handoff) { completed, total ->
                // Notification UI must not be able to interrupt a file transaction.
                runCatching { callback.onProgress(completed, total) }
            }
            // Publishing already succeeded. A skipped return must not invalidate the installed pack.
            if (handoff != null) runCatching {
                handoff.returnToGame()
                callback.onGameReturned()
            }
        }
        ""
    } catch (error: Exception) {
        runCatching { archive.close() }
        error.message ?: "原生文件寫入失敗"
    }

    override fun limbusPid(): Int {
        val p = ProcessBuilder("/system/bin/pidof", "com.ProjectMoon.LimbusCompany").start()
        if (!p.waitFor(3, TimeUnit.SECONDS)) {
            p.destroyForcibly()
            return 0
        }
        return p.inputStream.bufferedReader().use { it.readLine()?.trim()?.substringBefore(' ')?.toIntOrNull() ?: 0 }
    }

    override fun destroy() { kotlin.system.exitProcess(0) }
}
