package com.lcpatch

import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import com.lody.virtual.client.core.VirtualCore
import com.lody.virtual.client.ipc.VActivityManager
import com.lody.virtual.client.ipc.VPackageManager
import com.lody.virtual.helper.compat.ActivityManagerCompat
import com.lody.virtual.os.VEnvironment
import com.lody.virtual.remote.InstallOptions
import java.io.File
import java.security.MessageDigest

data class ContainerStatus(val available: Boolean, val hostInstalled: Boolean, val imported: Boolean,
    val needsSync: Boolean, val nativeReady: Boolean, val error: String? = null) {
    val ready: Boolean get() = available && hostInstalled && imported && !needsSync && nativeReady
}

/** Host package APIs and VirtualApp only. No RootShell or Stellar dependency. Call on an IO worker. */
class ContainerRuntimeManager(private val context: Context) {
    companion object { const val GAME = "com.ProjectMoon.LimbusCompany" }
    private val paths = ContainerFiles(context.filesDir)
    private val receipt = File(paths.root, ".game-source")

    private data class Source(val apks: List<File>, val identity: String)

    @Suppress("DEPRECATION")
    private fun installedSource(): Source? {
        val info = try { context.packageManager.getPackageInfo(GAME, 0) }
            catch (_: PackageManager.NameNotFoundException) { return null }
        val app = requireNotNull(info.applicationInfo)
        val apks = listOf(File(app.sourceDir)) + app.splitSourceDirs.orEmpty().sorted().map(::File)
        return Source(apks, "${info.longVersionCode}:${info.lastUpdateTime}:" + containerApkIdentity(apks))
    }

    private fun requireEngine() {
        check(ContainerEngineHealth.started && ContainerEngineHealth.initialized && ContainerEngineHealth.failure == null) {
            ContainerEngineHealth.failure ?: "容器引擎尚未啟動"
        }
    }

    private fun deployment() = ContainerNativeLibraries(VEnvironment.getAppLibDirectory(GAME))

    fun status(): ContainerStatus {
        val available = ContainerEngineHealth.started && ContainerEngineHealth.initialized && ContainerEngineHealth.failure == null
        var source: Source? = null
        var imported = false
        return try {
            source = installedSource()
            requireEngine()
            imported = VirtualCore.get().isAppInstalled(GAME)
            val nativeReady = source != null && imported && deployment().isComplete(source.apks)
            val sourceMatches = source != null && receipt.isFile && receipt.readText() == source.identity && imported &&
                VPackageManager.get().getApplicationInfo(GAME, 0, 0)?.let {
                    containerSourcesMatch(source.apks, it.sourceDir, it.splitSourceDirs.orEmpty().toList())
                } == true
            ContainerStatus(true, source != null, imported, !sourceMatches || !nativeReady, nativeReady)
        } catch (error: Exception) {
            ContainerStatus(available, source != null, imported, true, false, error.message)
        }
    }

    private inline fun logged(action: String, block: () -> Unit) {
        ContainerLog.event(context, "INFO", "container.$action.start", "package=$GAME")
        try {
            block()
            // startActivity accepts a request before the guest Application is created.
            if (action != "launch") ContainerLog.event(context, "INFO", "container.$action.success", "package=$GAME")
        } catch (error: Throwable) {
            ContainerLog.event(context, "ERROR", "container.$action.failed", error.stackTraceToString())
            throw error
        }
    }

    private inline fun <T> operation(action: () -> T): T {
        PatchOperationGate.begin {}
        try { return action() } finally { PatchOperationGate.end() }
    }

    fun syncInstalledGame() = logged("sync") { operation { paths.locked { syncLocked() } } }

    private fun syncLocked() {
        requireEngine()
        val source = installedSource() ?: error("請先在裝置安裝 Limbus Company")
        stopGame()
        // Invalidate before mutation; failed or interrupted imports must be retried.
        receipt.delete()
        val options = InstallOptions.makeOptions(true, false, InstallOptions.UpdateStrategy.FORCE_UPDATE)
        val result = VirtualCore.get().installPackageSync(source.apks.first().absolutePath, options)
        check(result.isSuccess && result.packageName == GAME) { "容器遊戲同步失敗：${result.error.orEmpty()}" }
        val virtual = VPackageManager.get().getApplicationInfo(GAME, 0, 0) ?: error("容器安裝記錄缺失")
        // MODE_APP_USE_OUTSIDE_APK: PackageParserEx.initApplicationAsUser obtains all
        // split paths from the unhooked system PackageManager on each query. Do not
        // install splits independently or mutate a client-side ApplicationInfo copy.
        check(containerSourcesMatch(source.apks, virtual.sourceDir, virtual.splitSourceDirs.orEmpty().toList())) {
            "容器 split APK 記錄不完整，請確認遊戲更新已完成後重新同步"
        }
        deployment().ensure(source.apks)
        check(installedSource()?.identity == source.identity) { "同步期間遊戲已更新，請重新同步" }
        val next = File(paths.root, ".game-source.next")
        next.writeText(source.identity)
        ContainerFiles.move(next, receipt)
    }

    fun launchGame() = logged("launch") { operation { paths.locked {
        check(PatchModeStore(context).read() == PatchMode.CONTAINER) { "目前不是容器模式" }
        requireEngine()
        val state = status()
        check(state.available && state.hostInstalled) { state.error ?: "裝置尚未安裝遊戲" }
        if (state.needsSync) logged("sync") { syncLocked() }
        else { stopGame(); deployment().ensure(requireNotNull(installedSource()).apks) }
        val repository = TranslationRepository(context)
        check(repository.activeName() == "尚未選擇" || !repository.translationEnabled() ||
            repository.inspectRuntime().let { it.ready && it.fontReady }) { "容器漢化尚未準備完成" }
        val intent = VirtualCore.get().getLaunchIntent(GAME, 0) ?: error("找不到容器遊戲啟動入口")
        val result = VActivityManager.get().startActivity(intent, 0)
        check(result == ActivityManagerCompat.START_SUCCESS || result == ActivityManagerCompat.START_TASK_TO_FRONT) {
            "容器無法啟動遊戲畫面（VirtualApp 狀態碼 $result）"
        }
        ContainerLog.event(context, "INFO", "container.launch.accepted", "已送出遊戲畫面啟動請求（狀態碼 $result）")
    } } }

    fun stopGame() = logged("stop") {
        requireEngine()
        val manager = VActivityManager.get()
        manager.killAppByPkg(GAME, 0)
        val deadline = SystemClock.elapsedRealtime() + 5000
        while (manager.getRunningAppProcesses(GAME, 0).any { it.pid > 0 && it.packageName == GAME }) {
            check(SystemClock.elapsedRealtime() < deadline) { "容器遊戲尚未停止" }
            Thread.sleep(50)
        }
    }
}

internal fun containerSourcesMatch(apks: List<File>, base: String?, splits: List<String>): Boolean =
    apks.isNotEmpty() && !base.isNullOrBlank() &&
        apks.first().canonicalFile == File(base).canonicalFile &&
        apks.drop(1).map { it.canonicalFile }.toSet() == splits.map { File(it).canonicalFile }.toSet()

/** Content + paths cover split replacement, same-version updates and a changed installation path. */
internal fun containerApkIdentity(apks: List<File>): String {
    require(apks.isNotEmpty())
    val digest = MessageDigest.getInstance("SHA-256")
    apks.forEach { apk ->
        require(apk.isFile) { "遊戲 APK 缺失" }
        digest.update(apk.absolutePath.toByteArray(Charsets.UTF_8)); digest.update(0.toByte())
        apk.inputStream().use { input -> val buffer = ByteArray(65536)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        digest.update(0.toByte())
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
