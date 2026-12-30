package com.lcpatch

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.annotation.Keep
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface PresenceRpc {
    fun publish(id: Long): Boolean
    fun poll(): Int
    fun clear()
}

@Keep
internal object DiscordBridge : PresenceRpc {
    external override fun publish(id: Long): Boolean
    external override fun poll(): Int
    external override fun clear()
}

internal enum class PresenceStatus {
    IDLE, WAITING_FOR_GAME, CONNECTING, ACCEPTED, GAME_TIMEOUT, TIMED_OUT, FAILED, STOPPED
}

internal fun presenceSummary(
    supported: Boolean,
    installed: Boolean,
    sharing: Boolean,
    status: PresenceStatus
): String = when {
    !supported -> "此版本未包含 Discord SDK"
    !installed -> "Discord 未安裝或已停用"
    !sharing -> "開啟後，從概觀啟動遊戲時會分享 Limbus Company 與遊玩時間"
    else -> when (status) {
        PresenceStatus.IDLE -> "等待你從 LCPatch 啟動遊戲"
        PresenceStatus.WAITING_FOR_GAME -> "正在等候遊戲啟動"
        PresenceStatus.CONNECTING -> "遊戲執行中，正在連線至 Discord"
        PresenceStatus.ACCEPTED -> "Discord 已接受遊戲狀態分享"
        PresenceStatus.GAME_TIMEOUT -> "未偵測到遊戲，請從 LCPatch 再試一次"
        PresenceStatus.TIMED_OUT -> "連線逾時，請從 LCPatch 重新啟動遊戲"
        PresenceStatus.FAILED -> "分享失敗，請檢查 Discord 登入狀態與 LCPatch 授權"
        PresenceStatus.STOPPED -> "已停止分享，下次從 LCPatch 啟動遊戲時恢復"
    }
}

private class DiscordTimeout : IllegalStateException("Discord 回應逾時")

// Launches, service commands and SDK callbacks are serialized on the main thread.
internal class PresenceSessions {
    private val state = MutableStateFlow(PresenceStatus.IDLE)
    val status: StateFlow<PresenceStatus> = state.asStateFlow()
    private var generation = 0L
    private val client = Mutex()

    fun begin(): Long {
        val id = ++generation
        state.value = PresenceStatus.WAITING_FOR_GAME
        return id
    }

    fun stop(result: PresenceStatus = PresenceStatus.STOPPED) {
        ++generation
        state.value = result
    }

    fun isCurrent(id: Long) = id == generation

    fun report(id: Long, status: PresenceStatus) {
        if (isCurrent(id)) state.value = status
    }

    suspend fun monitor(id: Long, watch: suspend () -> PresenceStatus) {
        try {
            // A cancelled service may still be finishing a PID read before it clears the singleton client.
            client.withLock {
                if (!isCurrent(id)) return
                val result = watch()
                if (isCurrent(id)) stop(result)
            }
        } catch (e: Throwable) {
            if (isCurrent(id)) stop(when (e) {
                is TimeoutCancellationException, is DiscordTimeout -> PresenceStatus.TIMED_OUT
                is CancellationException -> PresenceStatus.STOPPED
                else -> PresenceStatus.FAILED
            })
            throw e
        }
    }
}

private const val EXTRA_SESSION = "presence_session"
private val sessions = PresenceSessions()

internal object LimbusPresence {
    const val KEY = "limbus_discord_presence"
    val supported get() = BuildConfig.DISCORD_APPLICATION_ID > 0L
    val status: StateFlow<PresenceStatus> = sessions.status

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getApplicationInfo("com.discord", 0).enabled
    }.getOrDefault(false)

    fun stop(context: Context) = stop(context, PresenceStatus.STOPPED)

    private fun stop(context: Context, result: PresenceStatus) {
        sessions.stop(result)
        if (supported) runCatching { context.stopService(Intent(context, LimbusPresenceService::class.java)) }
            .onFailure { warn(context, "discord.stop", it) }
    }

    fun warn(context: Context, event: String, error: Throwable) {
        runCatching { LogRepository.append(context, "WARN", event, error.javaClass.simpleName) }
    }

    // Called only for an explicit game launch. A missing RPC client must never block the game.
    fun start(activity: Activity) {
        if (!supported) return
        runCatching {
            if (!activity.getSharedPreferences("app_state", 0).getBoolean(KEY, false)) return
            val id = sessions.begin()
            check(installed(activity)) { "請先安裝 Discord" }
            System.loadLibrary("discord_partner_sdk")
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", Activity::class.java).invoke(null, activity)
            System.loadLibrary("lcpatch_presence")
            val intent = Intent(activity, LimbusPresenceService::class.java).putExtra(EXTRA_SESSION, id)
            checkNotNull(activity.startForegroundService(intent))
        }.onFailure {
            stop(activity, PresenceStatus.FAILED)
            warn(activity, "discord.init", it)
        }
    }
}

internal suspend fun watchLimbus(
    rpc: PresenceRpc,
    applicationId: Long,
    readPid: suspend () -> Int,
    report: (PresenceStatus) -> Unit = {},
    wait: suspend (Long) -> Unit = { delay(it) }
): PresenceStatus {
    var pid = 0
    for (attempt in 1..15) {
        wait(1000)
        pid = readPid()
        if (pid > 0) break
    }
    if (pid <= 0) return PresenceStatus.GAME_TIMEOUT
    report(PresenceStatus.CONNECTING)
    check(rpc.publish(applicationId)) { "Discord 無法啟動" }
    try {
        var accepted = false
        var elapsed = 0L
        while (true) {
            val interval = if (accepted) 1000L else 100L
            wait(interval)
            elapsed += interval
            val status = rpc.poll()
            check(status >= 0) { "Discord 未接受遊戲狀態" }
            if (!accepted && status > 0) {
                accepted = true
                report(PresenceStatus.ACCEPTED)
            }
            if (!accepted && elapsed >= 15000L) throw DiscordTimeout()
            if (elapsed >= 15000L) {
                if (readPid() != pid) return PresenceStatus.STOPPED
                elapsed = 0L
            }
        }
    } finally {
        rpc.clear()
    }
}

class LimbusPresenceService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: Job? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "stop" || !LimbusPresence.supported ||
            !getSharedPreferences("app_state", 0).getBoolean(LimbusPresence.KEY, false)) {
            sessions.stop()
            session?.cancel()
            stopSelf()
            return START_NOT_STICKY
        }
        val id = intent?.getLongExtra(EXTRA_SESSION, -1L) ?: -1L
        if (!sessions.isCurrent(id)) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        session?.cancel()
        try {
            showNotification()
        } catch (e: Exception) {
            sessions.stop(PresenceStatus.FAILED)
            LimbusPresence.warn(this, "discord.foreground", e)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        session = scope.launch {
            try {
                sessions.monitor(id) {
                    if (TranslationRepository(this@LimbusPresenceService).rootMode()) {
                        watchRoot(id)
                    } else {
                        NativeStorageClient.use(this@LimbusPresenceService, presence = true) { service ->
                            track(id) { service.limbusPid() }
                        }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: LinkageError) {
                LimbusPresence.warn(this@LimbusPresenceService, "discord.native", e)
            } catch (e: Exception) {
                LimbusPresence.warn(this@LimbusPresenceService, "discord.session", e)
            } finally { stopSelf(startId) }
        }
        return START_NOT_STICKY
    }

    private fun showNotification() {
        val channel = "limbus_presence"
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(channel, "Discord 豐富狀態", NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, 0, Intent(this, javaClass).setAction("stop"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(this, channel)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Limbus Company")
            .setContentText("Discord 豐富狀態")
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "停止分享", stop).build())
            .build()
        startForeground(12404, notification)
    }

    // Keep one fixed command for the session, without repeated su prompts or arbitrary shell input.
    private suspend fun watchRoot(id: Long) = withContext(Dispatchers.IO) {
        val command = "while read tick; do /system/bin/pidof com.ProjectMoon.LimbusCompany || echo 0; done"
        val process = ProcessBuilder("su", "-c", command).start()
        try {
            val output = process.inputStream.bufferedReader()
            track(id) {
                process.outputStream.write(10)
                process.outputStream.flush()
                withTimeout(10000) {
                    while (!output.ready() && process.isAlive) delay(100)
                    output.readLine()?.trim()?.toIntOrNull() ?: 0
                }
            }
        } finally { process.destroy() }
    }

    private suspend fun track(id: Long, readPid: suspend () -> Int) = withContext(Dispatchers.Main.immediate) {
        watchLimbus(DiscordBridge, BuildConfig.DISCORD_APPLICATION_ID, {
            withContext(Dispatchers.IO) { readPid() }
        }, report = { sessions.report(id, it) })
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
