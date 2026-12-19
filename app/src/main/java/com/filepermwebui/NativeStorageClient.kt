package com.lcpatch

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal object NativeStorageClient {
    const val STELLAR_MANAGER = "roro.stellar.manager"
    const val STELLAR_DOWNLOAD = "https://github.com/roro2239/Stellar/releases/latest"

    fun managerInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getApplicationInfo(STELLAR_MANAGER,0).enabled
    }.getOrDefault(false)

    // Stellar officially implements this API through its Shizuku compatibility layer.
    // The API library is a client protocol; it does not install Shizuku Manager.
    fun status(context: Context): String = runCatching {
        when {
            !managerInstalled(context) -> "未安裝 Stellar"
            !Shizuku.pingBinder() -> "未啟動或相容層未開啟"
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> "已授權"
            else -> "未授權"
        }
    }.getOrDefault("未啟動")

    // A notification may start a fresh app process before the compatibility binder arrives.
    suspend fun awaitAuthorization(context: Context): Boolean {
        if (!managerInstalled(context)) return false
        repeat(20) {
            if (Shizuku.pingBinder()) return status(context) == "已授權"
            delay(100)
        }
        return status(context) == "已授權"
    }

    suspend fun <T> use(context: Context, presence: Boolean = false, block: suspend (INativeStorageService) -> T): T {
        check(status(context) == "已授權") { "請先啟動 Stellar、開啟 Shizuku 相容層，並授予 LCPatch 權限" }
        val args = Shizuku.UserServiceArgs(ComponentName(context, NativeStorageService::class.java))
            .daemon(false).processNameSuffix(if (presence) "limbus-presence" else "native-storage").debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE).tag(if (presence) "lcpatch-presence" else "lcpatch-native-storage-v2")
        var connection: ServiceConnection? = null
        try {
            val service = withTimeout(15_000L) {
                suspendCancellableCoroutine<INativeStorageService> { continuation ->
                    val callback = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                            if (!continuation.isActive) return
                            if (binder == null || !binder.pingBinder()) continuation.resumeWithException(IllegalStateException("Stellar 文件服務無法連接"))
                            else continuation.resume(INativeStorageService.Stub.asInterface(binder))
                        }
                        override fun onServiceDisconnected(name: ComponentName?) {
                            if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Stellar 文件服務已中斷"))
                        }
                        override fun onBindingDied(name: ComponentName?) = onServiceDisconnected(name)
                        override fun onNullBinding(name: ComponentName?) = onServiceConnected(name, null)
                    }
                    connection = callback
                    Shizuku.bindUserService(args, callback)
                }
            }
            return withContext(Dispatchers.IO) { block(service) }
        } finally {
            connection?.let { runCatching { Shizuku.unbindUserService(args, it, true) } }
        }
    }
}
