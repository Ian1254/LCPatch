package com.lcpatch

import android.app.Application
import android.content.Context
import android.util.Log
import com.lody.virtual.client.core.VirtualCore
import io.github.libxposed.service.XposedService
import io.github.libxposed.service.XposedServiceHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal enum class ModuleScopeStatus(val label: String) {
    CONNECTING("正在連接"), DISCONNECTED("尚未連接"),
    ENABLED("已啟用"), NOT_GRANTED("尚未授權遊戲")
}

class ModernApp : Application() {
    private var startupFailure: Throwable? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        if (getProcessName() != packageName) {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
                ?: Thread.UncaughtExceptionHandler { _, _ -> android.os.Process.killProcess(android.os.Process.myPid()) }
            val recorded = java.util.concurrent.atomic.AtomicBoolean()
            val record: (Thread, Throwable) -> Unit = { thread, error ->
                if (recorded.compareAndSet(false, true))
                    ContainerLog.event(this, "ERROR", "container.crash", "thread=${thread.name}\n${error.stackTraceToString()}")
            }
            val handler = ContainerCrashHandler(record, previous)
            Thread.setDefaultUncaughtExceptionHandler(handler)
            // A guest crash reporter may replace the default and wait for network/analytics
            // before delegating. Record main-thread bind failures before entering that chain.
            Thread.currentThread().uncaughtExceptionHandler = ContainerCrashHandler(record,
                Thread.UncaughtExceptionHandler { thread, error ->
                    (Thread.getDefaultUncaughtExceptionHandler() ?: handler).uncaughtException(thread, error)
                })
        }
        try {
            VirtualCore.get().startup(this, ContainerVirtualConfig(packageName))
            ContainerEngineHealth.started = true
        } catch (error: Throwable) {
            ContainerEngineHealth.failed("VirtualCore.startup", error)
            // Android installs the host LogProvider after attachBaseContext.
            startupFailure = error
        }
    }

    override fun onCreate() {
        super.onCreate()
        startupFailure?.let { error ->
            ContainerLog.event(this, "ERROR", "container.engine.startup.failed", error.stackTraceToString())
            startupFailure = null
        }
        try {
            if (ContainerEngineHealth.started) {
                VirtualCore.get().initialize(object : VirtualCore.VirtualInitializer() {})
                check(VirtualCore.get().isStartup) { "VirtualCore startup incomplete" }
                ContainerEngineHealth.initialized = true
            }
        } catch (error: Throwable) {
            ContainerEngineHealth.failed("VirtualCore.initialize", error)
            ContainerLog.event(this, "ERROR", "container.engine.initialize.failed", error.stackTraceToString())
        }
        // Also works when VirtualCore.startup failed before assigning its process type.
        if (getProcessName() != packageName) return
        background.launch {
            try { CrashDiagnostics.capture(this@ModernApp) }
            catch (error: Exception) { Log.e("LCPatch", "Background diagnostic collection failed", error) }
            TranslationRepository(this@ModernApp).migrateRuntime()
        }
        XposedServiceHelper.registerListener(object : XposedServiceHelper.OnServiceListener {
            override fun onServiceBind(value: XposedService) = bindScope(value)
            override fun onServiceDied(value: XposedService) = unbindScope(value)
        })
    }

    companion object {
        private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val mutableScope = MutableStateFlow(ModuleScopeStatus.CONNECTING)
        internal val scopeStatus = mutableScope.asStateFlow()
        private var service: XposedService? = null
        private var requestId = 0L

        @Synchronized private fun bindScope(value: XposedService) {
            service = value
            mutableScope.value = ModuleScopeStatus.CONNECTING
            refreshScope()
        }

        @Synchronized private fun unbindScope(value: XposedService) {
            if (service !== value) return
            service = null
            requestId++
            mutableScope.value = ModuleScopeStatus.DISCONNECTED
        }

        @Synchronized internal fun refreshScope() {
            val current = service
            val request = ++requestId
            if (current == null) {
                mutableScope.value = ModuleScopeStatus.DISCONNECTED
                return
            }
            background.launch {
                val status = try {
                    if (current.scope.contains(LogProvider.GAME)) ModuleScopeStatus.ENABLED else ModuleScopeStatus.NOT_GRANTED
                } catch (_: Exception) {
                    ModuleScopeStatus.DISCONNECTED
                }
                synchronized(Companion) {
                    if (request == requestId) mutableScope.value = status
                }
            }
        }
    }
}
