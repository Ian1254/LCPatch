package com.lcpatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * User-initiated native overlay, independent of MainActivity's lifecycle.
 * No game-exit watcher or automatic restore is installed.
 */
class TranslationApplyService : Service() {
    companion object {
        private const val ACTION_APPLY = "com.lcpatch.APPLY_NATIVE_OVERLAY"
        private const val EXTRA_PACK_PATH = "pack_path"
        private const val EXTRA_LAUNCH = "launch_game"
        private const val CHANNEL_ID = "lcpatch_translation_apply"
        private const val RESULT_CHANNEL_ID = "lcpatch_translation_result"
        private const val PROGRESS_ID = 12401
        private const val RESULT_ID = 12402

        private fun ensureChannels(manager: NotificationManager) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "漢化套用進度", NotificationManager.IMPORTANCE_LOW)
            )
            manager.createNotificationChannel(
                NotificationChannel(RESULT_CHANNEL_ID, "漢化套用結果", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }

        fun start(context: Context, packPath: String, launchGame: Boolean = false) {
            check(BackgroundApplyState.begin(packPath)) { "已有套用工作正在執行" }
            val intent = Intent(context, TranslationApplyService::class.java).apply {
                action = ACTION_APPLY
                putExtra(EXTRA_PACK_PATH, packPath)
                putExtra(EXTRA_LAUNCH, launchGame)
            }
            try { context.startForegroundService(intent) } catch (error: Exception) {
                BackgroundApplyState.finish(error.message ?: "無法啟動套用", true)
                throw error
            }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val manager by lazy { getSystemService(NotificationManager::class.java) }
    private var running = false
    private var lastUpdate = 0L
    private var completed = 0
    private var total = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(manager)
    }

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun baseNotification(title: String, detail: String): Notification.Builder =
        Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(detail)
            .setContentIntent(openAppIntent())
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PRIVATE)

    private fun progressNotification(done: Int, count: Int): Notification {
        val text = if (count > 0) "正在套用語言資源 · $done / $count 個檔案"
            else "正在準備漢化文件"
        return baseNotification("正在套用漢化", text)
            .setOngoing(true)
            .setProgress(count, done, count <= 0)
            .build()
    }

    @Synchronized private fun reportProgress(done: Int, count: Int) {
        BackgroundApplyState.progress(ApplyProgress("正在寫入語言資源", done, count))
        completed = done
        total = count
        val now = SystemClock.elapsedRealtime()
        if (done < count && now - lastUpdate < 250L) return
        lastUpdate = now
        manager.notify(PROGRESS_ID, progressNotification(done, count))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val packPath = intent?.getStringExtra(EXTRA_PACK_PATH)
        if (running) return START_NOT_STICKY
        if (intent?.action != ACTION_APPLY || packPath.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        running = true
        manager.cancel(RESULT_ID)
        val notification = progressNotification(0, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(PROGRESS_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(PROGRESS_ID, notification)
        }

        scope.launch {
            var resultTitle = "漢化套用完成"
            var resultDetail = ""
            try {
                val repository = TranslationRepository(this@TranslationApplyService)
                check(!repository.rootMode()) {
                    "目前不是 Stellar 無 Root 模式"
                }
                check(NativeStorageClient.awaitAuthorization(this@TranslationApplyService)) {
                    "請先啟動 Stellar 並授權 LCPatch"
                }
                val entry = repository.nativePack(packPath)
                val launch = intent.getBooleanExtra(EXTRA_LAUNCH, false)
                val automatic = launch && automaticHandoff(repository.targetLanguage().id, Build.VERSION.SDK_INT)
                val returned = AtomicBoolean(false)
                repository.apply(entry, launchGame = launch, nativeProgress = { done, count ->
                    reportProgress(done, count)
                }, progress = { value -> BackgroundApplyState.progress(value) },
                    onReturnConfirmed = { returned.set(true) },
                    onLaunchReady = {
                        val hint = if (automatic) "點標題並確認下載，解壓時會暫回 LCPatch，套用後自動返回遊戲"
                            else "遊戲解壓語言檔時，點此回 LCPatch，套用完成再切回遊戲"
                        runCatching { manager.notify(PROGRESS_ID, baseNotification("漢化已準備好", hint).setOngoing(true).build()) }
                        BackgroundApplyState.requestLaunch()
                    })
                if (automatic && !returned.get()) {
                    resultTitle = "漢化已套用，未確認返回遊戲"
                    resultDetail = "已完成漢化，若未自動返回，請從最近使用的應用程式切回原遊戲"
                } else resultDetail = "已處理 $completed / $total 個 JSON"
                runCatching { LogRepository.append(this@TranslationApplyService, "INFO",
                    "translation.background_applied", resultDetail) }
            } catch (error: CancellationException) {
                resultTitle = "漢化套用中斷"
                resultDetail = "工作已中斷，可點擊通知回 LCPatch 重新套用"
            } catch (error: Throwable) {
                resultTitle = "漢化套用失敗"
                resultDetail = error.message ?: error.javaClass.simpleName
                runCatching { LogRepository.append(this@TranslationApplyService, "ERROR",
                    "translation.background_apply_failed", resultDetail) }
            } finally {
                stopForeground(STOP_FOREGROUND_REMOVE)
                runCatching { manager.notify(RESULT_ID, Notification.Builder(this@TranslationApplyService, RESULT_CHANNEL_ID)
                    .setSmallIcon(if (resultTitle == "漢化套用完成")
                        android.R.drawable.stat_sys_download_done else android.R.drawable.stat_notify_error)
                    .setContentTitle(resultTitle)
                    .setContentText(resultDetail)
                    .setContentIntent(openAppIntent())
                    .setAutoCancel(true)
                    .setStyle(Notification.BigTextStyle().bigText(resultDetail))
                    .build()) }
                BackgroundApplyState.finish(resultDetail, resultTitle != "漢化套用完成")
                running = false
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
