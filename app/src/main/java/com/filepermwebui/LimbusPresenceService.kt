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

internal object LimbusPresence {
    const val KEY = "limbus_discord_presence"
    val supported get() = BuildConfig.DISCORD_APPLICATION_ID > 0L

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getApplicationInfo("com.discord", 0).enabled
    }.getOrDefault(false)

    fun stop(context: Context) {
        if (supported) runCatching { context.stopService(Intent(context, LimbusPresenceService::class.java)) }
            .onFailure { warn(context, "discord.stop", it) }
    }

    fun warn(context: Context, event: String, error: Throwable) {
        runCatching { LogRepository.append(context, "WARN", event, error.javaClass.simpleName) }
    }

    // Called only for an explicit game launch. A missing RPC client must never block the game.
    fun start(activity: Activity) {
        if (!supported || !activity.getSharedPreferences("app_state", 0).getBoolean(KEY, false)) return
        runCatching {
            check(installed(activity)) { "請先安裝 Discord" }
            System.loadLibrary("discord_partner_sdk")
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", Activity::class.java).invoke(null, activity)
            System.loadLibrary("lcpatch_presence")
            activity.startForegroundService(Intent(activity, LimbusPresenceService::class.java))
        }.onFailure { warn(activity, "discord.init", it) }
    }
}

internal suspend fun watchLimbus(
    rpc: PresenceRpc,
    applicationId: Long,
    readPid: suspend () -> Int,
    wait: suspend (Long) -> Unit = { delay(it) }
) {
    var pid = 0
    for (attempt in 1..15) {
        wait(1000)
        pid = readPid()
        if (pid > 0) break
    }
    if (pid <= 0) return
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
            if (status > 0) accepted = true
            check(accepted || elapsed < 15000L) { "Discord 回應逾時" }
            if (elapsed >= 15000L) {
                if (readPid() != pid) return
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
            stopSelf()
            return START_NOT_STICKY
        }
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
        val previous = session
        previous?.cancel()
        session = scope.launch {
            try {
                previous?.join()
                if (TranslationRepository(this@LimbusPresenceService).rootMode()) {
                    watchRoot()
                } else {
                    NativeStorageClient.use(this@LimbusPresenceService, presence = true) { service ->
                        track { service.limbusPid() }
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

    // Keep one fixed command for the session, without repeated su prompts or arbitrary shell input.
    private suspend fun watchRoot() = withContext(Dispatchers.IO) {
        val command = "while read tick; do /system/bin/pidof com.ProjectMoon.LimbusCompany || echo 0; done"
        val process = ProcessBuilder("su", "-c", command).start()
        try {
            val output = process.inputStream.bufferedReader()
            track {
                process.outputStream.write(10)
                process.outputStream.flush()
                withTimeout(10000) {
                    while (!output.ready() && process.isAlive) delay(100)
                    output.readLine()?.trim()?.toIntOrNull() ?: 0
                }
            }
        } finally { process.destroy() }
    }

    private suspend fun track(readPid: suspend () -> Int) = withContext(Dispatchers.Main.immediate) {
        watchLimbus(DiscordBridge, BuildConfig.DISCORD_APPLICATION_ID, {
            withContext(Dispatchers.IO) { readPid() }
        })
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
