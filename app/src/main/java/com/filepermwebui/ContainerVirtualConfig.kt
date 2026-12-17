package com.lcpatch

import android.app.Application
import android.system.Os
import android.util.Log
import com.lody.virtual.client.core.SettingConfig
import com.lody.virtual.client.core.VirtualCore
import java.io.File

internal object ContainerEngineHealth {
    @Volatile var started = false
    @Volatile var initialized = false
    @Volatile var failure: String? = null
    fun failed(stage: String, error: Throwable) {
        failure = "$stage: ${error.javaClass.simpleName}: ${error.message.orEmpty()}"
        Log.e("LCPatchContainer", stage, error)
    }
}

internal class ContainerVirtualConfig(private val hostPackage: String) : SettingConfig() {
    override fun getHostPackageName() = hostPackage
    // The arm64 host embeds the engine; no separate 64-bit helper application.
    override fun getPluginEnginePackageName(): String? = null

    override fun onLimbusSafetyAlert(callerPid: Int, summary: com.lody.virtual.helper.compat.LimbusSafetyAlert.Summary) {
        // SIGKILL and deliberate game exits do not pass through a Java crash handler.
        // Observe the engine's existing bounded alert metadata without suppressing it.
        ContainerLog.event(VirtualCore.get().context, "ERROR", "container.game.rejected",
            "遊戲在容器中顯示安全性警示。guestPid=$callerPid $summary")
    }

    override fun onLimbusApplicationCreated(application: Application) {
        if (application.packageName != ContainerRuntimeManager.GAME) return
        val host = VirtualCore.get().context
        ContainerLog.event(host, "INFO", "container.application.created", "已建立容器遊戲的 Application")
        val paths = ContainerFiles(host.filesDir)
        // A directory is the cross-process publication marker. SharedPreferences can be stale
        // in an already-created guest; never read guest preferences to determine host state.
        if (!paths.runtime.isDirectory) {
            ContainerLog.event(host, "INFO", "container.core.skipped", "未選取或已停用漢化，保留原版遊戲；runtime=${paths.runtime}")
            return
        }
        if (PatchModeStore(host).read() != PatchMode.CONTAINER &&
            !File(paths.runtime, ".lcpatch-version").isFile) {
            ContainerLog.event(host, "INFO", "container.core.skipped", "目前不是容器模式，且無已準備的容器漢化")
            return
        }
        try {
            check(File(paths.runtime, "ChineseFont.ttf").isFile) { "容器中文字型缺失" }
            check(paths.root.mkdirs() || paths.root.isDirectory)
            Os.setenv("LCPATCH_RUNTIME_DIR", paths.runtime.absolutePath, true)
            Os.setenv("LCPATCH_LOG_FILE", paths.log.absolutePath, true)
            val library = File(host.applicationInfo.nativeLibraryDir, "liblcpatch_core.so")
            ContainerLog.event(host, "INFO", "container.core.environment", "runtime=${paths.runtime}; log=${paths.log}; library=$library")
            System.load(library.absolutePath)
            ContainerLog.event(host, "INFO", "container.core.loaded", "liblcpatch_core.so 已載入；runtime=${paths.runtime}")
        } catch (error: Throwable) {
            ContainerEngineHealth.failed("容器核心注入失敗", error)
            ContainerLog.event(host, "ERROR", "container.core.failed", error.stackTraceToString())
        }
    }
}
