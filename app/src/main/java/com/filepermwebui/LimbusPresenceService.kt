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

@Keep
internal object DiscordBridge {
    external fun publish(id: Long): Boolean
    external fun poll(): Int
    external fun clear()
}

internal object LimbusPresence {
    const val KEY = "limbus_discord_presence"
    val supported get() = BuildConfig.DISCORD_APPLICATION_ID > 0L

    fun installed(context: Context): Boolean = runCatching {
        context.packageManager.getApplicationInfo("com.discord", 0).enabled
    }.getOrDefault(false)

    fun stop(context: Context) {
        if (supported) context.stopService(Intent(context, LimbusPresenceService::class.java))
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
        }.onFailure { LogRepository.append(activity, "WARN", "discord.init", it.javaClass.simpleName) }
    }
}

internal suspend fun watchLimbus(
    readPid: suspend () -> Int,
    wait: suspend (Long) -> Unit = { delay(it) },
    onStart: suspend () -> Unit
) {
    var pid = 0
    repeat(15) {
        if (pid == 0) {
            wait(1000)
            pid = readPid()
        }
    }
    if (pid <= 0) return
    onStart()
    do {
        wait(15000)
    } while (readPid() == pid)
}

class LimbusPresenceService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: Job? = null
    private var published = false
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
        session?.cancel()
        clear()
        session = scope.launch {
            try {
                if (TranslationRepository(this@LimbusPresenceService).rootMode()) {
                    watchRoot()
                } else {
                    NativeStorageClient.use(this@LimbusPresenceService, presence = true) { service ->
                        watchLimbus({ service.limbusPid() }) { publish() }
                    }
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                LogRepository.append(this@LimbusPresenceService, "WARN", "discord.session", e.javaClass.simpleName)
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
            watchLimbus({
                process.outputStream.write(10)
                process.outputStream.flush()
                withTimeout(10000) {
                    while (!output.ready() && process.isAlive) delay(100)
                    output.readLine()?.trim()?.toIntOrNull() ?: 0
                }
            }) { publish() }
        } finally { process.destroy() }
    }

    private suspend fun publish() = withContext(Dispatchers.Main.immediate) {
        check(DiscordBridge.publish(BuildConfig.DISCORD_APPLICATION_ID))
        published = true
        var status = 0
        withTimeout(15000) {
            while (status == 0) {
                delay(100)
                status = DiscordBridge.poll()
            }
        }
        check(status > 0) { "Discord 未接受遊戲狀態" }
    }

    private fun clear() {
        if (published) DiscordBridge.clear()
        published = false
    }

    override fun onDestroy() {
        scope.cancel()
        clear()
        super.onDestroy()
    }
}
