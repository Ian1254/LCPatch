package com.lcpatch

import android.Manifest
import android.content.pm.PackageManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.viewModels
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.animation.animateContentSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt
import com.lcpatch.SystemButton as Button
import com.lcpatch.SystemCard as Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.Text
import com.lcpatch.SystemTextButton as TextButton
import com.lcpatch.SystemArrowPreference as ArrowPreference
import com.lcpatch.SystemSwitchPreference as SwitchPreference
import com.lcpatch.SystemDropdownPreference as OverlayDropdownPreference
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.icon.extended.Home
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import com.kyant.backdrop.backdrops.layerBackdrop
import rikka.shizuku.Shizuku

private val PreferenceItemModifier = Modifier
private val PageTransitionEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)

private data class PageScrollPosition(val index: Int, val offset: Int)

class MainActivity : ComponentActivity() {
    private val mainTasks: MainTaskViewModel by viewModels()
    private var resumeRevision by mutableIntStateOf(0)
    private val logs by lazy { LogRepository(this) }
    private val translations by lazy { TranslationRepository(this) }
    private val updates by lazy { AppUpdateRepository(this) }
    private val appPrefs by lazy { getSharedPreferences("app_state", MODE_PRIVATE) }
    override fun onResume() {
        super.onResume()
        resumeRevision++
        Thread({
            try { CrashDiagnostics.capture(this) }
            catch (error: Exception) { android.util.Log.e("LCPatch", "Background diagnostic collection failed", error) }
        }, "LCPatch-resume-diagnostics").start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var themeMode by remember { mutableStateOf(appPrefs.getString("theme_mode", "system") ?: "system") }
            var systemUiStyle by remember { mutableStateOf(SystemUiStyle.fromId(appPrefs.getString("system_ui_style", null))) }
            SystemUiTheme(systemUiStyle, themeMode) {
                App(themeMode, systemUiStyle, { value -> systemUiStyle = value; appPrefs.edit().putString("system_ui_style", value.id).apply() }) { value -> themeMode = value; appPrefs.edit().putString("theme_mode", value).apply() }
            }
        }
        handleApplyFromNotification(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleApplyFromNotification(intent)
    }

    private fun handleApplyFromNotification(intent: Intent?) {
        if (intent?.action != TranslationApplyService.ACTION_NOTIFICATION_APPLY) return
        val packPath = intent.getStringExtra(TranslationApplyService.EXTRA_NOTIFICATION_PACK)
        intent.action = null // Prevent onResume or task re-entry from replaying the action.
        runCatching {
            require(!packPath.isNullOrBlank()) { "通知內沒有指定漢化包" }
            check(!mainTasks.applying.value && mainTasks.installingEntryKey.value == null) {
                "另一項操作尚未完成，請稍後再從通知套用"
            }
            TranslationApplyService.start(this, packPath)
        }.onFailure { error ->
            LogRepository.append(this, "ERROR", "translation.notification_action_failed",
                error.message ?: "無法從通知啟動套用")
            android.widget.Toast.makeText(this, error.message ?: "無法啟動漢化套用", android.widget.Toast.LENGTH_LONG).show()
        }
    }

    private suspend fun prepareStellarGuide(packPath: String) {
        check(NativeStorageClient.status(this@MainActivity) == "已授權") { "請先授權 Stellar" }
        check(packageManager.getLaunchIntentForPackage(LogProvider.GAME) != null) {
            "找不到遊戲啟動入口"
        }
        TranslationApplyService.prepare(this, packPath)
        launchGame()
    }

    @Composable
    private fun App(themeMode: String, systemUiStyle: SystemUiStyle, onSystemUiStyle: (SystemUiStyle) -> Unit, onThemeMode: (String) -> Unit) {
        val taskState = mainTasks
        var page by rememberSaveable { mutableIntStateOf(if (appPrefs.getBoolean("onboarding_done", false)) OVERVIEW else ONBOARDING) }
        var navigationStack by rememberSaveable { mutableStateOf(intArrayOf()) }
        var navigationDirection by rememberSaveable { mutableIntStateOf(1) }
        val topPages = TOP_LEVEL_PAGES
        val pagerState = rememberPagerState(initialPage = topPages.indexOf(page).coerceAtLeast(0), pageCount = { topPages.size })
        val pagePosition by remember(pagerState) {
            derivedStateOf {
                pagerState.currentPage + pagerState.currentPageOffsetFraction
            }
        }
        var topNavigationTarget by rememberSaveable { mutableIntStateOf(pagerState.currentPage) }
        var topNavigationTransaction by rememberSaveable { mutableIntStateOf(0) }
        var revision by remember { mutableIntStateOf(0) }
        var refreshingLogs by remember { mutableStateOf(false) }
        var events by remember { mutableStateOf<List<LogEvent>>(emptyList()) }
        var diagnosticBusy by remember { mutableStateOf(false) }
        var showClearLogDialog by rememberSaveable { mutableStateOf(false) }
        var notice by taskState.notice
        var noticeDetailsOpen by remember(notice?.id) { mutableStateOf(false) }
        var latestRelease by taskState.latestRelease
        var checkingUpdate by taskState.checkingUpdate
        var updateProgress by taskState.updateProgress
        var downloadedUpdate by taskState.downloadedUpdate
        var catalog by remember { mutableStateOf<List<TranslationEntry>>(emptyList()) }
        var catalogLoading by remember { mutableStateOf(false) }
        var catalogError by remember { mutableStateOf<String?>(null) }
        var transfer by taskState.transfer
        var localApplyProgress by taskState.applyProgress
        var localApplying by taskState.applying
        var processingPackPath by taskState.processingPackPath
        val backgroundApply by BackgroundApplyState.state.collectAsState()
        val applying = localApplying || backgroundApply.busy
        val applyProgress = if (backgroundApply.busy) backgroundApply.progress else localApplyProgress
        var selectedStellarPath by rememberSaveable { mutableStateOf(appPrefs.getString("stellar_selected_pack", appPrefs.getString("shizuku_selected_pack", null))) }
        var installingEntryKey by taskState.installingEntryKey
        var nativeDownloadEntryKey by taskState.nativeDownloadEntryKey
        val downloadEntryKey = installingEntryKey ?: nativeDownloadEntryKey
        var changingTargetLanguage by taskState.changingTargetLanguage
        var downloadedPacks by remember { mutableStateOf<List<DownloadedTranslation>>(emptyList()) }
        var packMenuOpen by rememberSaveable { mutableStateOf(false) }
        var packMenuLoading by remember { mutableStateOf(true) }
        var packDeleteMode by rememberSaveable { mutableStateOf(false) }
        var packDeleteSelection by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
        var confirmPackDelete by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(downloadedPacks) {
            packDeleteSelection=ArrayList(packDeleteSelection.filter {path -> downloadedPacks.any {it.path==path}})
        }
        var mode by remember { mutableStateOf(translations.patchMode()) }
        var containerStatus by remember { mutableStateOf<ContainerStatus?>(null) }
        var containerChecking by remember { mutableStateOf(false) }
        var containerRevision by remember { mutableIntStateOf(0) }
        var stellarStatus by remember { mutableStateOf(NativeStorageClient.status(this@MainActivity)) }
        var activeName by remember { mutableStateOf(translations.activeName()) }
        var activeScript by remember { mutableStateOf(translations.activeScript()) }
        var activeVersion by remember { mutableStateOf(translations.activeVersion()) }
        var activePackPath by remember { mutableStateOf(translations.activePackPath()) }
        var translationEnabled by remember { mutableStateOf(translations.translationEnabled()) }
        var targetLanguage by remember { mutableStateOf(translations.targetLanguage()) }
        var fontName by remember { mutableStateOf(translations.fontName()) }
        var activePackRevision by remember { mutableIntStateOf(0) }
        var runtimeInspection by remember(mode, activeName, activeVersion, translationEnabled, targetLanguage.id, activePackRevision) {
            mutableStateOf(RuntimeInspection())
        }
        val scopeStatus by ModernApp.scopeStatus.collectAsState()
        var rootStatus by remember { mutableStateOf("未檢查") }
        var navigationStyle by remember { mutableStateOf(appPrefs.getString("navigation_style", "floating") ?: "floating") }
        var blurEnabled by remember { mutableStateOf(appPrefs.getBoolean("blur_enabled", true)) }
        var hazeRendererEnabled by remember { mutableStateOf(appPrefs.getBoolean("haze_renderer_enabled", false)) }
        val environmentOverlayState = rememberEnvironmentStatusOverlayState()
        var updateChannel by remember { mutableStateOf(appPrefs.getString("update_channel", "stable") ?: "stable") }
        var showUpdatePrompts by remember { mutableStateOf(appPrefs.getBoolean("show_update_prompts", true)) }
        var dismissedUpdateVersion by rememberSaveable { mutableStateOf<String?>(null) }
        fun setUpdatePrompts(enabled: Boolean) {
            showUpdatePrompts = enabled
            if (enabled) dismissedUpdateVersion = null
            appPrefs.edit().putBoolean("show_update_prompts", enabled).apply()
        }
        val overviewListState = rememberLazyListState()
        val settingsListState = rememberLazyListState()
        val logsListState = rememberLazyListState()
        val aboutListState = rememberLazyListState()
        val updateListState = rememberLazyListState()
        val downloadListState = rememberLazyListState()
        val onboardingListState = rememberLazyListState()
        val downloadedListState = rememberLazyListState()
        val displayListState = rememberLazyListState()
        val conversionListState = rememberLazyListState()
        val pageListState = when (page) {
            OVERVIEW -> overviewListState
            SETTINGS -> settingsListState
            LOGS -> logsListState
            ABOUT -> aboutListState
            UPDATE -> updateListState
            DOWNLOAD -> downloadListState
            ONBOARDING -> onboardingListState
            DOWNLOADED -> downloadedListState
            DISPLAY -> displayListState
            else -> conversionListState
        }
        val pageScrollPositions = remember { mutableMapOf<Int, PageScrollPosition>() }
        LaunchedEffect(page, pageListState) {
            pageScrollPositions[page]?.let { saved ->
                withFrameNanos { }
                withFrameNanos { }
                pageListState.scrollToItem(saved.index, saved.offset)
            }
            snapshotFlow {
                PageScrollPosition(
                    pageListState.firstVisibleItemIndex,
                    pageListState.firstVisibleItemScrollOffset
                )
            }.collect { pageScrollPositions[page] = it }
        }
        val overviewScrollBehavior = MiuixScrollBehavior()
        val settingsScrollBehavior = MiuixScrollBehavior()
        val logsScrollBehavior = MiuixScrollBehavior()
        val aboutScrollBehavior = MiuixScrollBehavior()
        val updateScrollBehavior = MiuixScrollBehavior()
        val downloadScrollBehavior = MiuixScrollBehavior()
        val onboardingScrollBehavior = MiuixScrollBehavior()
        val downloadedScrollBehavior = MiuixScrollBehavior()
        val displayScrollBehavior = MiuixScrollBehavior()
        val conversionScrollBehavior = MiuixScrollBehavior()
        val scope = rememberCoroutineScope()
        fun exportDiagnostic(share: Boolean) {
            if (diagnosticBusy) return
            diagnosticBusy = true
            scope.launch {
                try {
                    val intent: Intent? = withContext(Dispatchers.IO) {
                        if (share) logs.shareIntent() else { logs.saveDiagnostic(); null }
                    }
                    revision++
                    if (intent != null) startActivity(intent)
                    else taskState.success(if (logs.selectedFolder() == null) "診斷文件已存至 App 暫存區，請使用分享功能取得" else "診斷文件已儲存至所選資料夾")
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    taskState.error("診斷匯出失敗：${error.message}")
                } finally { diagnosticBusy = false }
            }
        }
        fun clearDiagnostics() {
            if (diagnosticBusy) return
            diagnosticBusy = true
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { logs.clear() }
                    revision++
                    taskState.success("日誌與診斷快照已清除")
                } catch (error: Exception) {
                    if (error is kotlinx.coroutines.CancellationException) throw error
                    taskState.error("清除失敗：${error.message}")
                } finally {
                    diagnosticBusy = false
                }
            }
        }
        LaunchedEffect(topNavigationTransaction, topNavigationTarget) {
            if (pagerState.currentPage != topNavigationTarget || pagerState.currentPageOffsetFraction != 0f) {
                pagerState.animateScrollToPage(
                    page = topNavigationTarget,
                    animationSpec = tween(440, easing = PageTransitionEasing)
                )
            }
        }
        // Capture independently: new events notify the observer and restart the read effect.
        LaunchedEffect(refreshingLogs) {
            if (!refreshingLogs) return@LaunchedEffect
            try {
                withContext(Dispatchers.IO) { CrashDiagnostics.capture(this@MainActivity, force = true) }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                taskState.error("重新收集診斷失敗：${error.message}")
            } finally {
                refreshingLogs = false
            }
        }
        LaunchedEffect(revision, refreshingLogs) {
            if (refreshingLogs) return@LaunchedEffect
            try {
                events = withContext(Dispatchers.IO) { logs.read() }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                // Logging another event here would trigger the same failing observer again.
                android.util.Log.w("LCPatch", "Unable to read logs", error)
                taskState.info("無法讀取日誌：${error.message}")
            }
        }
        val game = remember(resumeRevision) { gameInfo() }
        fun refreshActivePack() {
            activeName = translations.activeName()
            activeScript = translations.activeScript()
            activeVersion = translations.activeVersion()
            activePackPath = translations.activePackPath()
            translationEnabled = translations.translationEnabled()
            // Reapplying the same pack also invalidates the previous runtime check.
            activePackRevision++
        }
        DisposableEffect(translations) {
            val stopObserving = translations.observeActivePack(::refreshActivePack)
            refreshActivePack()
            onDispose { stopObserving() }
        }
        DisposableEffect(mode) {
            if (mode == PatchMode.CONTAINER) return@DisposableEffect onDispose {}
            val received = Shizuku.OnBinderReceivedListener { stellarStatus = NativeStorageClient.status(this@MainActivity) }
            val dead = Shizuku.OnBinderDeadListener { stellarStatus = NativeStorageClient.status(this@MainActivity) }
            val permission = Shizuku.OnRequestPermissionResultListener { _, _ -> stellarStatus = NativeStorageClient.status(this@MainActivity) }
            Shizuku.addBinderReceivedListenerSticky(received)
            Shizuku.addBinderDeadListener(dead)
            Shizuku.addRequestPermissionResultListener(permission)
            onDispose {
                Shizuku.removeBinderReceivedListener(received)
                Shizuku.removeBinderDeadListener(dead)
                Shizuku.removeRequestPermissionResultListener(permission)
            }
        }
        // The fixed HTTPS link is for an external browser. VirtualApp's private
        // VIEW filters only handle telephone, messaging and xdja schemes.
        @android.annotation.SuppressLint("UnsafeImplicitIntentLaunch")
        fun requestStellar() {
            if (mode != PatchMode.STELLAR_NATIVE) return
            runCatching {
                if(!NativeStorageClient.managerInstalled(this@MainActivity)) {
                    startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(NativeStorageClient.STELLAR_DOWNLOAD)))
                    taskState.info("請安裝 Stellar，啟動服務並開啟 Shizuku 相容層後返回")
                    return
                }
                if(!Shizuku.pingBinder()) {
                    packageManager.getLaunchIntentForPackage(NativeStorageClient.STELLAR_MANAGER)?.let {startActivity(it)}
                    taskState.info("請在 Stellar 啟動服務並開啟 Shizuku 相容層後返回")
                    return
                }
                if (NativeStorageClient.status(this@MainActivity) == "已授權") {
                    stellarStatus = "已授權"
                    taskState.info("Stellar 已授權，可套用原生語言文件")
                } else Shizuku.requestPermission(101)
            }.onFailure { taskState.error(it.message ?: "無法請求 Stellar 權限") }
        }
        val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if(uri!=null) {
                runCatching {logs.setSelectedFolder(uri)}
                    .onSuccess {taskState.success("診斷文件位置已更新")}
                    .onFailure {taskState.error("無法儲存資料夾授權：${it.message}")}
                revision++
            }
        }
        val fontPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) scope.launch {
                runCatching { withContext(Dispatchers.IO) { translations.setCustomFont(uri, contentName(uri)) } }
                    .onSuccess { fontName = translations.fontName(); taskState.success("已匯入字型；重新套用漢化後生效") }
                    .onFailure { taskState.error("字型匯入失敗：${it.message}") }
            }
        }
        val customPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null && !applying && installingEntryKey == null) {
                localApplying = true
                taskState.launchTask {
                runCatching { translations.importCustom(uri, contentName(uri)) }
                    .onSuccess { downloadedPacks = translations.downloaded(); taskState.success("已匯入 ${it.name}") }
                    .onFailure { taskState.error("漢化匯入失敗：${it.message}") }
                localApplying = false
                }
            }
        }
        DisposableEffect(Unit) {
            val observer = logs.observe { revision++ }
            onDispose { logs.stopObserving(observer) }
        }
        fun refreshCatalog() {
            if (catalogLoading) return
            taskState.clearError()
            catalogLoading = true
            catalogError = null
            val requestedMode = translations.patchMode()
            val requestedLanguage = translations.targetLanguage().id
            taskState.launchTask {
                runCatching { translations.fetchCatalog() }
                    .onSuccess {
                        if (requestedMode == translations.patchMode() && requestedLanguage == translations.targetLanguage().id) {
                            catalog = it
                            if(requestedMode == PatchMode.STELLAR_NATIVE) downloadedPacks=translations.downloaded()
                        }
                    }
                    .onFailure {
                        if (requestedMode == translations.patchMode() && requestedLanguage == translations.targetLanguage().id) {
                            catalogError = it.message ?: "無法取得漢化清單"
                            taskState.error(catalogError!!) { refreshCatalog() }
                        }
                    }
                catalogLoading = false
                if (requestedMode != translations.patchMode() || requestedLanguage != translations.targetLanguage().id) refreshCatalog()
            }
        }
        LaunchedEffect(page) {
            if (page == DOWNLOAD && catalog.isEmpty() && !catalogLoading) refreshCatalog()
        }
        LaunchedEffect(notice,noticeDetailsOpen) {
            notice?.let { current ->
                if (!noticeDetailsOpen) {
                    delay(if (current.kind == UiNoticeKind.Error) 6500 else 3200)
                    taskState.dismissNotice()
                }
            }
        }
        fun checkScopeStatus() {
            ModernApp.refreshScope()
        }
        fun refreshRootStatus(showNotice: Boolean) {
            if (mode != PatchMode.ROOT_LSPOSED || rootStatus == "正在請求") return
            // Mark the check as running synchronously, and use the composition
            // scope so an onResume effect restart cannot cancel the Root prompt.
            rootStatus = "正在請求"
            scope.launch {
                val granted = withContext(Dispatchers.IO) { requestRoot() }
                rootStatus = if (granted) "已授權" else "未取得授權"
                if (showNotice) {
                    if (granted) taskState.success("Root 權限已授予")
                    else taskState.error("未取得 Root 權限，套用漢化時將無法寫入遊戲資料")
                }
            }
        }
        fun checkRootStatus() {
            refreshRootStatus(showNotice = true)
        }
        LaunchedEffect(backgroundApply.revision) {
            if (backgroundApply.result != null && backgroundApply.revision > taskState.consumedBackgroundRevision) {
                taskState.consumedBackgroundRevision = backgroundApply.revision
                nativeDownloadEntryKey = null
                if (backgroundApply.failed) taskState.error(backgroundApply.result ?: "套用失敗")
                else taskState.success(backgroundApply.result ?: "漢化套用完成")
            }
        }
        LaunchedEffect(resumeRevision) { refreshCatalog() }
        LaunchedEffect(page, resumeRevision, mode) {
            if (mode == PatchMode.ROOT_LSPOSED && (page == OVERVIEW || page == ONBOARDING)) {
                // Restore accurate state after launch/resume without spamming notices.
                refreshRootStatus(showNotice = false)
                ModernApp.refreshScope()
            } else if (!mode.fullTranslation) {
                rootStatus = "未檢查"
                stellarStatus = NativeStorageClient.status(this@MainActivity)
                activeName = translations.activeName()
                translationEnabled = translations.translationEnabled()
            }
        }
        LaunchedEffect(mode, resumeRevision, containerRevision, page, applying) {
            if (mode == PatchMode.CONTAINER && !applying && (page == OVERVIEW || page == ONBOARDING)) {
                containerChecking = true
                try { containerStatus = withContext(Dispatchers.IO) { ContainerRuntimeManager(this@MainActivity).status() } }
                finally { containerChecking = false }
            }
        }
        fun syncContainer() {
            if (applying || containerChecking || installingEntryKey != null) return
            localApplying = true
            containerChecking = true
            taskState.launchTask {
                try {
                    withContext(Dispatchers.IO) { ContainerRuntimeManager(this@MainActivity).syncInstalledGame() }
                    taskState.success("容器遊戲已同步")
                } catch (error: kotlinx.coroutines.CancellationException) { throw error }
                catch (error: Exception) { taskState.error(error.message ?: "容器同步失敗") }
                finally { containerRevision++; containerChecking = false; localApplying = false }
            }
        }
        val onboardingDone = appPrefs.getBoolean("onboarding_done", false)
        fun applyNavigation(next: NavigationState) {
            page = next.page
            navigationStack = next.stack
            navigationDirection = next.direction
        }
        fun navigateTo(target: Int) {
            val topIndex = topPages.indexOf(target)
            if (topIndex >= 0) {
                val pagerSettledAtTarget =
                    pagerState.settledPage == topIndex &&
                        pagerState.currentPageOffsetFraction == 0f
                if (
                    topIndex == topNavigationTarget &&
                    page in topPages &&
                    pagerSettledAtTarget
                ) return
                topNavigationTarget = topIndex
                topNavigationTransaction += 1
            }
            applyNavigation(NavigationState(page, navigationStack, navigationDirection).navigateTo(target))
        }
        fun navigateBack() {
            applyNavigation(NavigationState(page, navigationStack, navigationDirection).navigateBack())
        }
        var permissionReapplyPath by rememberSaveable { mutableStateOf<String?>(null) }
        var resumeLaunchAfterPermission by rememberSaveable { mutableStateOf(false) }
        var launchSelectedGame: () -> Unit = {}
        fun startNativeApply(path: String) {
            runCatching { TranslationApplyService.start(this@MainActivity, path) }
                .onFailure {
                    nativeDownloadEntryKey = null
                    taskState.error(it.message ?: "無法啟動套用")
                }
        }
        val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val resume = resumeLaunchAfterPermission
            resumeLaunchAfterPermission = false
            val reapplyPath = permissionReapplyPath
            permissionReapplyPath = null
            if (granted && reapplyPath != null) {
                if (!applying && installingEntryKey == null) startNativeApply(reapplyPath)
                else nativeDownloadEntryKey = null
            } else if (granted && resume) launchSelectedGame()
            else if (resume || reapplyPath != null) {
                nativeDownloadEntryKey = null
                taskState.error("需要通知權限才能套用")
            }
        }
        launchSelectedGame = launch@{
            if (applying || installingEntryKey != null) return@launch
            if (mode == PatchMode.CONTAINER) {
                localApplying = true
                taskState.launchTask {
                    try {
                        withContext(Dispatchers.IO) { ContainerRuntimeManager(this@MainActivity).launchGame() }
                    } catch (error: kotlinx.coroutines.CancellationException) { throw error }
                    catch (error: Exception) { taskState.error(error.message ?: "容器遊戲啟動失敗") }
                    finally { localApplying = false }
                }
                return@launch
            }
            if (mode == PatchMode.ROOT_LSPOSED) { launchGame(); return@launch }
            val pack = downloadedPacks.firstOrNull { it.path == selectedStellarPath }
                ?: downloadedPacks.firstOrNull { it.name == activeName }
            if (pack == null) { launchGame(); return@launch }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                resumeLaunchAfterPermission = true
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                return@launch
            }
            localApplying = true
            taskState.launchTask {
                try {
                    prepareStellarGuide(pack.path)
                    taskState.info("遊戲進入標題畫面後，點擊通知套用漢化")
                } catch (error: Exception) { taskState.error(error.message ?: "無法準備漢化") }
                finally { localApplying = false }
            }
        }
        fun applyNativePack(path: String) {
            if(applying || installingEntryKey != null) return
            if (NativeStorageClient.status(this@MainActivity) != "已授權") {
                nativeDownloadEntryKey = null
                taskState.error("請先授權 Stellar")
                return
            }
            selectedStellarPath=path
            appPrefs.edit().putString("stellar_selected_pack",path).apply()
            if(Build.VERSION.SDK_INT>=33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
                permissionReapplyPath=path
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else startNativeApply(path)
        }
        fun applySavedPack(pack: DownloadedTranslation) {
            if (applying || downloadEntryKey != null) return
            if (!mode.fullTranslation) {
                applyNativePack(pack.path)
                return
            }
            localApplying = true
            localApplyProgress = ApplyProgress("正在準備漢化", 0, 0)
            processingPackPath = pack.path
            taskState.launchTask {
                try {
                    translations.apply(pack) { value -> withContext(Dispatchers.Main.immediate) { localApplyProgress = value } }
                    refreshActivePack()
                    taskState.success("已套用，重啟遊戲後生效")
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    taskState.error("套用失敗：${error.message}")
                } finally {
                    localApplying = false
                    localApplyProgress = null
                    processingPackPath = null
                }
            }
        }
        LaunchedEffect(packMenuOpen, mode) {
            if (packMenuOpen) {
                packMenuLoading = true
                try {
                    downloadedPacks = translations.downloaded()
                } catch (error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch (error: Exception) {
                    packMenuOpen = false
                    taskState.error("無法讀取已下載漢化：${error.message}")
                }
                finally { packMenuLoading = false }
            }
        }
        LaunchedEffect(page, resumeRevision, applying, installingEntryKey, mode) {
            if (!applying && installingEntryKey == null) {
                if (!mode.fullTranslation || page == OVERVIEW || page == DOWNLOAD || page == DOWNLOADED || page == CONVERSION) {
                    try {
                        downloadedPacks = translations.downloaded()
                    } catch (error: kotlinx.coroutines.CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        taskState.error("無法讀取已下載漢化：${error.message}")
                    }
                }
            }
        }
        val inspectionInProgress = mode.fullTranslation && page == OVERVIEW && !applying
        var checkingRuntime by remember { mutableStateOf(false) }
        LaunchedEffect(inspectionInProgress, resumeRevision, rootStatus, activeName, activeVersion, translationEnabled, targetLanguage.id, activePackRevision) {
            if (!mode.fullTranslation) runtimeInspection = RuntimeInspection()
            if (inspectionInProgress) {
                checkingRuntime = true
                try { runtimeInspection = withContext(Dispatchers.IO) { translations.inspectRuntime() } }
                finally { checkingRuntime = false }
            }
        }
        fun convertCurrent(conversion: TextConversion) {
            if(applying || installingEntryKey != null) return
            val wanted=if(conversion.id=="traditional") "繁體" else "簡體"
            if(activeScript==wanted) return
            localApplying = true
            processingPackPath="active"
            localApplyProgress = ApplyProgress("正在讀取目前套用的漢化",0,0)
            taskState.launchTask {
                try {
                    translations.convertActive(conversion) {value ->
                        withContext(Dispatchers.Main.immediate) {localApplyProgress = value}
                    }
                    activeName=translations.activeName()
                    activeScript=translations.activeScript()
                    translationEnabled=translations.translationEnabled()
                    downloadedPacks=translations.downloaded()
                    runtimeInspection=withContext(Dispatchers.IO) {translations.inspectRuntime()}
                    taskState.success("轉換完成，重啟遊戲後生效")
                } catch(error: kotlinx.coroutines.CancellationException) {
                    throw error
                } catch(error: Exception) {
                    taskState.error("轉換失敗：${error.message}")
                } finally {
                    localApplying = false
                    processingPackPath=null
                    localApplyProgress = null
                }
            }
        }
        fun changeTargetLanguage(language: OverrideLanguage) {
            if (applying || installingEntryKey != null || language == targetLanguage) return
            val previousLanguage = targetLanguage
            targetLanguage = language
            translations.setTargetLanguage(language)
            localApplying = true
            changingTargetLanguage = true
            localApplyProgress = ApplyProgress("正在讀取漢化清單", 0, 0)
            taskState.launchTask {
                runCatching {
                    val packs = translations.downloaded()
                    withContext(Dispatchers.Main.immediate) { downloadedPacks = packs }
                    val hasInstalled=mode.fullTranslation && activeName!="尚未選擇"
                    if(hasInstalled) translations.reapplyInstalled {value ->
                        withContext(Dispatchers.Main.immediate) {localApplyProgress = value}
                    }
                    hasInstalled
                }.onSuccess {
                    activeScript = translations.activeScript()
                    taskState.success(if (!it) {
                        "覆蓋語言已設為 ${language.label}"
                    } else {
                        "已更新，重啟遊戲後生效"
                    })
                }.onFailure {
                    targetLanguage = previousLanguage
                    translations.setTargetLanguage(previousLanguage)
                    taskState.error("切換覆蓋語言失敗：${it.message}")
                }
                localApplying = false
                changingTargetLanguage = false
                localApplyProgress = null
                catalog = emptyList()
                refreshCatalog()
            }
        }
        // The content URI and package MIME type select the system APK installer.
        @android.annotation.SuppressLint("UnsafeImplicitIntentLaunch")
        fun installDownloadedUpdate() {
            val apk = downloadedUpdate ?: return
            val uri = FileProvider.getUriForFile(this, "com.lcpatch.files", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { startActivity(intent) }
                .onFailure { taskState.error("無法開啟系統安裝畫面：" + it.message) }
        }

        lateinit var downloadAppUpdate: (AppRelease) -> Unit
        downloadAppUpdate = { release ->
            if (updateProgress == null) {
                taskState.clearError()
                updateProgress = TransferProgress(release.apkName, 0, -1, 0)
                taskState.launchTask {
                    runCatching {
                        updates.download(release) { value ->
                            withContext(Dispatchers.Main.immediate) { updateProgress = value }
                        }
                    }.onSuccess {
                        downloadedUpdate = it
                        updateProgress = null
                        taskState.success("LCPatch " + release.version + " 已下載，可以開始安裝")
                    }.onFailure {
                        updateProgress = null
                        taskState.error(
                            "更新下載失敗：" + (it.message ?: it.javaClass.simpleName)
                        ) { downloadAppUpdate(release) }
                    }
                }
            }
        }

        fun checkAppUpdate() {
            if(updateProgress==null) taskState.checkForUpdate(updates,updateChannel)
        }
        LaunchedEffect(page, updateChannel, showUpdatePrompts) {
            if (page == UPDATE || (page == OVERVIEW && showUpdatePrompts)) checkAppUpdate()
        }

        lateinit var installTranslation: (TranslationEntry) -> Unit
        installTranslation = { entry ->
            if (downloadEntryKey == null && transfer?.finished != false && !applying) {
                taskState.clearError()
                installingEntryKey = entry.url
                transfer = TransferProgress(entry.name, 0, -1, 0)
                taskState.launchTask {
                    try {
                        val downloaded = translations.download(
                            entry,
                            progress = { value ->
                                withContext(Dispatchers.Main.immediate) { transfer = value }
                            },
                            preparation = { value ->
                                withContext(Dispatchers.Main.immediate) { localApplyProgress = value }
                            }
                        )
                        downloadedPacks = (downloadedPacks.filterNot { it.path == downloaded.path } + downloaded)
                            .sortedBy { it.name }
                        if (!mode.fullTranslation) {
                            nativeDownloadEntryKey = entry.url
                            transfer=null
                            localApplyProgress=null
                            installingEntryKey=null
                            applyNativePack(downloaded.path)
                            return@launchTask
                        }
                        localApplying = true
                        processingPackPath = downloaded.path
                        translations.apply(downloaded) { value ->
                            withContext(Dispatchers.Main.immediate) { localApplyProgress = value }
                        }
                        refreshActivePack()
                        transfer = null
                        taskState.success("已套用，重啟遊戲後生效")
                    } catch (error: Throwable) {
                        transfer = null
                        taskState.error(
                            "下載或套用失敗：" + (error.message ?: error.javaClass.simpleName)
                        ) { installTranslation(entry) }
                        LogRepository.append(
                            this@MainActivity,
                            "ERROR",
                            "translation.install_failed",
                            error.message ?: error.javaClass.simpleName
                        )
                    } finally {
                        localApplying = false
                        localApplyProgress = null
                        installingEntryKey = null
                        processingPackPath = null
                    }
                }
            }
        }

        BackHandler(enabled = page != OVERVIEW && (page != ONBOARDING || onboardingDone)) {
            if(page==DOWNLOADED && packDeleteMode) {packDeleteMode=false;packDeleteSelection=arrayListOf()} else navigateBack()
        }

        if(confirmPackDelete) SystemConfirmDialog("刪除漢化包", "確定刪除已選的 ${packDeleteSelection.size} 個漢化包？只移除下載內容，不影響遊戲內漢化。", "刪除",
            onDismiss={confirmPackDelete=false},onConfirm={
                confirmPackDelete=false
                if(!applying && installingEntryKey==null) {
                    val targets=downloadedPacks.filter {it.path in packDeleteSelection}
                    localApplying=true
                    taskState.launchTask {
                        try {
                            TranslationApplyService.cancelPreparation(this@MainActivity)
                            val failures=mutableListOf<String>()
                            targets.forEach {entry ->
                                try {translations.deleteDownloaded(entry)} catch(error: kotlinx.coroutines.CancellationException) {throw error}
                                catch(error: Exception) {failures+=entry.path;LogRepository.append(this@MainActivity,"ERROR","translation.delete_failed",error.message ?: entry.name)}
                            }
                            downloadedPacks=translations.downloaded()
                            packDeleteSelection=ArrayList(failures)
                            packDeleteMode=failures.isNotEmpty()
                            if(selectedStellarPath!=null && downloadedPacks.none {it.path==selectedStellarPath}) {
                                selectedStellarPath=null;appPrefs.edit().remove("stellar_selected_pack").remove("shizuku_selected_pack").apply()
                            }
                            if(failures.isEmpty()) taskState.success("已刪除 ${targets.size} 個漢化包")
                            else taskState.error("已刪除 ${targets.size-failures.size} 個；${failures.size} 個刪除失敗，已保留勾選，可重試")
                        } catch(error: kotlinx.coroutines.CancellationException) {throw error}
                        catch(error: Exception) {taskState.error("刪除未完成：${error.message}")}
                        finally {localApplying=false}
                    }
                }
            })

        val shellTarget = if (page in topPages) TOP_LEVEL_CONTAINER else page

        val renderPage: @Composable (Int, PaddingValues) -> Unit = { visiblePage, padding ->
            val visibleListState = when (visiblePage) {
                OVERVIEW -> overviewListState; SETTINGS -> settingsListState; LOGS -> logsListState
                ABOUT -> aboutListState; UPDATE -> updateListState; DOWNLOAD -> downloadListState; ONBOARDING -> onboardingListState
                DOWNLOADED -> downloadedListState; DISPLAY -> displayListState; else -> conversionListState
            }
            val visibleScrollBehavior = when (visiblePage) {
                OVERVIEW -> overviewScrollBehavior; SETTINGS -> settingsScrollBehavior; LOGS -> logsScrollBehavior
                ABOUT -> aboutScrollBehavior; UPDATE -> updateScrollBehavior; DOWNLOAD -> downloadScrollBehavior; ONBOARDING -> onboardingScrollBehavior
                DOWNLOADED -> downloadedScrollBehavior; DISPLAY -> displayScrollBehavior; else -> conversionScrollBehavior
            }
            val listModifier = if (visiblePage in topPages) {
                Modifier.fillMaxSize()
            } else {
                Modifier.fillMaxSize().nestedScroll(visibleScrollBehavior.nestedScrollConnection)
            }
            val hyper = LocalSystemUiStyle.current == SystemUiStyle.HyperOS4
            Box(Modifier.fillMaxSize()) {
                key(visiblePage) {
                    val listContent: @Composable () -> Unit = { LazyColumn(
                        state = visibleListState,
                        modifier = listModifier.clipToBounds(),
                        contentPadding = PaddingValues(
                            start = systemPageGutter(),
                            end = systemPageGutter(),
                            top = padding.calculateTopPadding() + 12.dp,
                            bottom = padding.calculateBottomPadding() + 16.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(if(visiblePage==LOGS) 0.dp else if (hyper) 12.dp else 8.dp)
                    ) {
                        if (!hyper && visiblePage in topPages) item { Spacer(Modifier.height(64.dp)) }
                        if (visiblePage == SETTINGS) item { SectionLabel("運作環境") }
                        if (visiblePage == SETTINGS || visiblePage == ONBOARDING) item {
                            Card {
                                OverlayDropdownPreference(
                                    title = "運作模式",
                                    items = PatchMode.entries.map { it.label },
                                    enabled = !applying && installingEntryKey == null && !catalogLoading && rootStatus != "正在請求" &&
                                        (!mode.fullTranslation || !translationEnabled || activeName == "尚未選擇"),
                                    selectedIndex = PatchMode.entries.indexOf(mode),
                                    onSelectedIndexChange = { index ->
                                        runCatching {
                                            translations.setPatchMode(PatchMode.entries[index])
                                            mode = translations.patchMode()
                                            targetLanguage = translations.targetLanguage()
                                            activeName = translations.activeName()
                                            activeScript = translations.activeScript()
                                            activeVersion = translations.activeVersion()
                                            activePackPath = translations.activePackPath()
                                            fontName = translations.fontName()
                                            translationEnabled = translations.translationEnabled()
                                            runtimeInspection = RuntimeInspection()
                                            downloadedPacks = emptyList()
                                            catalog = emptyList()
                                            TranslationApplyService.cancelPreparation(this@MainActivity)
                                            refreshCatalog()
                                        }.onFailure { taskState.error(it.message ?: "無法切換運作模式") }
                                    }
                                )
                                SystemModeHelp(last=true)
                            }
                        }
                        when (visiblePage) {
                            OVERVIEW -> overview(
                                mode = mode,
                                busy = applying || downloadEntryKey != null,
                                loadStatus = if (mode == PatchMode.CONTAINER)
                                    containerStatus?.let { if (it.ready) "容器與遊戲已就緒" else it.error ?: "請先同步容器遊戲" } ?: "尚未檢查容器"
                                    else "服務狀態：$stellarStatus",
                                loadAction = "授權／檢查 Stellar",
                                onAuthorize = ::requestStellar,
                                overlayState = environmentOverlayState,
                                containerStatus = containerStatus, containerChecking = containerChecking, onSyncContainer = ::syncContainer,
                                game = game,
                                events = events,
                                activeName = activeName,
                                activeScript = activeScript,
                                scopeStatus = scopeStatus.label,
                                rootStatus = rootStatus,
                                onCheckScope = ::checkScopeStatus,
                                onRequestRoot = { refreshRootStatus(showNotice=false) },
                                translationEnabled = translationEnabled,
                                onTranslationEnabled = { enabled ->
                                    if (!applying && installingEntryKey == null) {
                                    localApplying = true
                                    taskState.launchTask {
                                        runCatching { translations.setTranslationEnabled(enabled) }
                                            .onSuccess { translationEnabled = enabled; activeName = translations.activeName(); taskState.success("設定已更新，重啟遊戲後生效") }
                                            .onFailure { taskState.error("切換失敗：${it.message}") }
                                        localApplying = false
                                    }
                                    }
                                },
                                targetLanguage = targetLanguage,
                                runtimeInspection = runtimeInspection,
                                activeVersion = activeVersion,
                                checkingRuntime = checkingRuntime,
                                onDownload = { navigateTo(DOWNLOAD) },
                                onDownloaded = { navigateTo(DOWNLOADED) },
                                onLaunch = launchSelectedGame,
                                loadReady = if (mode == PatchMode.CONTAINER) containerStatus?.ready == true else stellarStatus == "已授權",
                                workProgress = applyProgress,
                                waitingForGame = mode == PatchMode.STELLAR_NATIVE && backgroundApply.waiting,
                                onChoosePack = { packMenuLoading = true; packMenuOpen = true },
                                selectedPack = if(!mode.fullTranslation) downloadedPacks.firstOrNull {it.path == selectedStellarPath} else null,
                                hasPackUpdate = catalog.any {
                                    safePackName(it.name) == activeName &&
                                        isNewerPackVersion(it.version, runtimeInspection.version ?: activeVersion)
                                },
                                downloadedUpdate = if (mode.fullTranslation) pendingDownloadedUpdate(downloadedPacks,
                                    activePackPath, activeName, runtimeInspection.version ?: activeVersion) else null,
                                onApplyUpdate = ::applySavedPack,
                                packMenu = {
                                    SystemPackMenu(packMenuOpen, downloadedPacks, packMenuLoading, activePackPath, activeName,
                                        runtimeInspection.version ?: activeVersion, onDismiss = { packMenuOpen = false },
                                        onDownload = { navigateTo(DOWNLOAD) }, onApply = ::applySavedPack)
                                }
                            )
                            SETTINGS -> settings(
                                mode = mode,
                                applyProgress = applyProgress,
                                applying = applying || installingEntryKey != null,
                                changingTargetLanguage = changingTargetLanguage,
                                activeScript = activeScript, hasActive = activeName != "尚未選擇",
                                convertingActive = processingPackPath == "active", onConversion = ::convertCurrent,
                                onFolder = { folderPicker.launch(logs.selectedFolder()) },
                                onAbout = { navigateTo(ABOUT) },
                                onUpdate = { navigateTo(UPDATE) },
                                showUpdatePrompts = showUpdatePrompts,
                                onShowUpdatePrompts = ::setUpdatePrompts,
                                onDisplay = { navigateTo(DISPLAY) },
                                targetLanguage = targetLanguage,
                                fontName = fontName,
                                onLanguage = ::changeTargetLanguage,
                                onFont = { fontPicker.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream")) },
                                hasCustomFont = translations.hasCustomFont(),
                                onClearFont = { translations.clearCustomFont(); fontName = translations.fontName(); taskState.success("已改用內建字型；重新套用漢化後生效") },
                                onImport = { customPackPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                                onReset = { logs.resetSelectedFolder(); revision++; taskState.success("已改回預設暫存位置") }
                            )
                            LOGS -> logPage(events)
                            ABOUT -> aboutPage(game)
                            UPDATE -> updatePage(
                                updateChannel = updateChannel,
                                onUpdateChannel = { value ->
                                    updateChannel = value
                                    appPrefs.edit().putString("update_channel", value).apply()
                                    latestRelease = null
                                },
                                release = latestRelease,
                                checkError = taskState.updateCheckError.value,
                                checkingUpdate = checkingUpdate,
                                updateProgress = updateProgress,
                                updateReady = downloadedUpdate != null,
                                checkUpdate = ::checkAppUpdate,
                                downloadUpdate = { latestRelease?.let(downloadAppUpdate) },
                                installUpdate = ::installDownloadedUpdate
                            )
                            DISPLAY -> displaySettings(
                                themeMode = themeMode,
                                systemUiStyle = systemUiStyle,
                                onSystemUiStyle = onSystemUiStyle,
                                navigationStyle = navigationStyle,
                                onNavigationStyle = { navigationStyle = it; appPrefs.edit().putString("navigation_style", it).apply() },
                                blurEnabled = blurEnabled,
                                onBlurEnabled = { enabled -> blurEnabled = enabled; appPrefs.edit().putBoolean("blur_enabled", enabled).apply() },
                                hazeRendererEnabled = hazeRendererEnabled,
                                onHazeRendererEnabled = { enabled ->
                                    hazeRendererEnabled = enabled
                                    appPrefs.edit().putBoolean("haze_renderer_enabled", enabled).apply()
                                },
                                onThemeMode = onThemeMode
                            )
                            ONBOARDING -> onboardingPage(
                                mode = mode,
                                containerStatus = containerStatus, containerChecking = containerChecking || applying,
                                onSyncContainer = ::syncContainer,
                                scopeStatus = scopeStatus.label,
                                rootStatus = rootStatus,
                                onCheckScope = ::checkScopeStatus,
                                onRequestRoot = ::checkRootStatus,
                                onDone = {
                                    appPrefs.edit().putBoolean("onboarding_done", true).apply()
                                    navigateTo(OVERVIEW)
                                }
                            )
                            DOWNLOAD -> downloadPage(
                                catalog,
                                downloadedPacks,
                                catalogLoading,
                                catalogError,
                                transfer,
                                applyProgress,
                                applying,
                                downloadEntryKey,
                                refresh = ::refreshCatalog,
                                install = installTranslation
                            )
                            DOWNLOADED -> downloadedPage(
                                entries = downloadedPacks,
                                applying = applying || downloadEntryKey != null,
                                processingPath = if (backgroundApply.busy) backgroundApply.packPath
                                    else if (localApplying) processingPackPath else null,
                                applyProgress = applyProgress,
                                activeName = activeName,
                                activePath = activePackPath,
                                installedVersion = runtimeInspection.version ?: activeVersion,
                                onApply = ::applySavedPack,
                                deleteMode = packDeleteMode,
                                selectedForDeletion = packDeleteSelection.toSet(),
                                onToggleDelete = { path ->
                                    if (!applying && downloadEntryKey == null) {
                                        packDeleteSelection = ArrayList(
                                            if (path in packDeleteSelection) packDeleteSelection - path else packDeleteSelection + path
                                        )
                                    }
                                }
                            )

                        }
                    } }
                    when (visiblePage) {
                        DOWNLOAD -> SystemListRefresh(catalogLoading, {
                            if (!catalogLoading && !applying && installingEntryKey == null) refreshCatalog()
                        }, padding.calculateTopPadding(), "重新整理漢化資源", listContent)
                        LOGS -> SystemListRefresh(refreshingLogs, {
                            if (!refreshingLogs && !diagnosticBusy) refreshingLogs = true
                        }, padding.calculateTopPadding(), "重新整理日誌", listContent)
                        else -> listContent()
                    }
                }
            }
        }

        val renderNotice: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize()) {
                notice?.let { currentNotice ->
                    val noticeModifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 18.dp,
                            end = 18.dp,
                            bottom = systemNoticeBottomOffset()
                        )
                    SystemNotice(currentNotice.message, currentNotice.kind == UiNoticeKind.Error,
                        if (taskState.retryAction != null) taskState::retry else null, noticeModifier,
                        onDetailsVisibleChange={noticeDetailsOpen=it})
                }
            }
        }

        SystemMaterialScope(blurEnabled) {
            AnimatedContent(
                targetState = shellTarget,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val direction = navigationDirection
                    val duration = 320
                    val easing = PageTransitionEasing
                    slideInHorizontally(tween(duration, easing = easing)) { direction * it } togetherWith
                        slideOutHorizontally(tween(duration, easing = easing)) { -direction * it }
                },
                label = "screen-transition"
            ) { animatedShell ->
            // AnimatedContent keeps outgoing and incoming branches alive together.
            // Each branch must own its recording layer so they never write into
            // the same GraphicsLayer during a transition.
            val branchBarBackdrop = rememberBarBackdrop()
            val branchHazeState = rememberHazeState()
            val activeHazeState = if (blurEnabled && hazeRendererEnabled) branchHazeState else null
            val activeBarBackdrop = if (blurEnabled && !hazeRendererEnabled) branchBarBackdrop else null
            val topLevelScreen = animatedShell == TOP_LEVEL_CONTAINER
            val visiblePage = if (topLevelScreen) page else animatedShell
            val visibleTitle = pageTitle(visiblePage)
            val visibleScrollBehavior = when (visiblePage) {
                OVERVIEW -> overviewScrollBehavior
                SETTINGS -> settingsScrollBehavior
                LOGS -> logsScrollBehavior
                ABOUT -> aboutScrollBehavior
                UPDATE -> updateScrollBehavior
                DOWNLOAD -> downloadScrollBehavior
                ONBOARDING -> onboardingScrollBehavior
                DOWNLOADED -> downloadedScrollBehavior
                DISPLAY -> displayScrollBehavior
                else -> conversionScrollBehavior
            }

            val activePanelBackdrop=if(blurEnabled) branchBarBackdrop else null
            CompositionLocalProvider(LocalSystemWindowBackdrop provides activePanelBackdrop) {
            SystemMaterialScope(blurEnabled) {
                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.systemBars.add(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
                    topBar = {
                        if (topLevelScreen) {
                            val titleList = when (page) { OVERVIEW -> overviewListState; LOGS -> logsListState; else -> settingsListState }
                            val collapse = if (systemUiStyle == SystemUiStyle.HyperOS4 || titleList.firstVisibleItemIndex > 0) 1f else
                                (titleList.firstVisibleItemScrollOffset / with(LocalDensity.current) { 64.dp.toPx() }).coerceIn(0f, 1f)
                            TopLevelProgressiveBar(backdrop = activeBarBackdrop, hazeState = activeHazeState,
                                pageTitles = topPages.map { if (it == OVERVIEW) "LCPatch" else pageTitle(it) }, pagePosition = pagePosition,
                                collapseFraction = collapse,
                                actions={ if(page==LOGS) SystemLogOverflow(diagnosticBusy,{exportDiagnostic(true)},{exportDiagnostic(false)},
                                    {if(!diagnosticBusy) showClearLogDialog=true}) })
                        } else {
                            TintedBar(activeBarBackdrop, hazeState = activeHazeState) {
                                SystemInnerTopBar(if(visiblePage==DOWNLOADED && packDeleteMode) "${packDeleteSelection.size} 項" else visibleTitle,
                                    {if(visiblePage==DOWNLOADED && packDeleteMode) {packDeleteMode=false;packDeleteSelection=arrayListOf()} else navigateBack()},
                                    visiblePage!=ONBOARDING||onboardingDone,visibleScrollBehavior) {
                                    if(visiblePage==DOWNLOADED) SystemPackDeleteActions(packDeleteMode,applying || installingEntryKey!=null,
                                        downloadedPacks.isNotEmpty(),packDeleteSelection.isNotEmpty(),packDeleteSelection.size==downloadedPacks.size,
                                        {packDeleteMode=true},
                                        {packDeleteSelection=ArrayList(if(packDeleteSelection.size==downloadedPacks.size) emptyList() else downloadedPacks.map {it.path})},
                                        {confirmPackDelete=true})
                                }
                            }
                        }
                    },
                    bottomBar = {
                        if (topLevelScreen) {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                SystemBottomNavigation(
                                    index = pagerState.currentPage,
                                    labels = listOf("概觀", "日誌", "設定"),
                                    icons = listOf(MiuixIcons.Home, Icons.Default.List, MiuixIcons.Settings),
                                    floating = navigationStyle == "floating",
                                    backdrop = activeBarBackdrop,
                                    hazeState = activeHazeState,
                                    targetIndex = topNavigationTarget,
                                    onSelected = { index -> topPages.getOrNull(index)?.let(::navigateTo) }
                                )
                            }
                        }
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (activeHazeState != null) Modifier.hazeSource(activeHazeState) else Modifier
                            )
                            .then(
                                if (activePanelBackdrop != null) Modifier.layerBackdrop(activePanelBackdrop) else Modifier
                            )
                            .background(MiuixTheme.colorScheme.surface)
                    ) {
                        if (topLevelScreen) {
                            HorizontalPager(
                                state = pagerState,
                                modifier = Modifier.fillMaxSize(),
                                beyondViewportPageCount = 1,
                                userScrollEnabled = false,
                                key = { topPages[it] }
                            ) { index ->
                                renderPage(topPages[index], padding)
                            }
                        } else {
                            renderPage(animatedShell, padding)
                        }
                    }
                }
            }
            }
            }

            renderNotice()
            val promptedRelease = latestRelease?.takeIf {
                showUpdatePrompts && page == OVERVIEW && !packMenuOpen && !checkingUpdate &&
                    !applying && downloadEntryKey == null && !backgroundApply.waiting && updateProgress == null &&
                    it.version != dismissedUpdateVersion && updates.isNewer(it.version, BuildConfig.VERSION_NAME)
            }
            if (promptedRelease != null) {
                fun dismissUpdatePrompt(suppress: Boolean) {
                    dismissedUpdateVersion = promptedRelease.version
                    if (suppress) setUpdatePrompts(false)
                }
                SystemAppUpdatePrompt(promptedRelease, BuildConfig.VERSION_NAME, updateChannel, onDismiss = ::dismissUpdatePrompt, onUpdate = { suppress ->
                    dismissUpdatePrompt(suppress)
                    navigateTo(UPDATE)
                    downloadAppUpdate(promptedRelease)
                })
            }
            EnvironmentStatusOverlayHost(
                state = environmentOverlayState,
                modifier = Modifier.fillMaxSize()
            )
            if (showClearLogDialog) {
                SystemConfirmDialog("清除所有日誌？", "將一併清除 App 日誌與已保存的遊戲診斷快照，此操作無法復原。", "確認清除",
                    onDismiss = { showClearLogDialog = false },
                    onConfirm = { showClearLogDialog = false; clearDiagnostics() })
            }
        }
    }

    private fun LazyListScope.overview(
        mode: PatchMode, busy: Boolean, loadStatus: String, loadAction: String, onAuthorize: () -> Unit,
        overlayState: EnvironmentStatusOverlayState,
        containerStatus: ContainerStatus?, containerChecking: Boolean, onSyncContainer: () -> Unit,
        game: GameInfo, events: List<LogEvent>, activeName: String, activeScript: String,
        scopeStatus: String, rootStatus: String,
        onCheckScope: () -> Unit, onRequestRoot: () -> Unit,
        translationEnabled: Boolean, onTranslationEnabled: (Boolean) -> Unit,
        targetLanguage: OverrideLanguage, runtimeInspection: RuntimeInspection, activeVersion: String?, checkingRuntime: Boolean,
        onDownload: () -> Unit, onDownloaded: () -> Unit, onLaunch: () -> Unit, loadReady: Boolean, workProgress: ApplyProgress?,
        waitingForGame: Boolean, onChoosePack: () -> Unit, selectedPack: DownloadedTranslation?,
        hasPackUpdate: Boolean, downloadedUpdate: DownloadedTranslation?, onApplyUpdate: (DownloadedTranslation) -> Unit,
        packMenu: @Composable () -> Unit
    ) {
        val state = OverviewUiState(activeName, activeScript, targetLanguage.label, translationEnabled,
            mode, game.installed, game.version, busy, scopeStatus, rootStatus, loadStatus,
            runtimeInspection.ready, runtimeInspection.fontReady, runtimeInspection.jsonFiles, translations.pcCoverageSummary(),
            if (mode.fullTranslation) runtimeInspection.version ?: activeVersion else activeVersion, loadReady, checkingRuntime)
        item { SystemTranslationPanel(state, onTranslationEnabled, onLaunch, onDownload, workProgress, selectedPack, waitingForGame,
            onChoosePack, hasPackUpdate, packMenu, downloadedUpdate, onApplyUpdate) }
        item { SystemQuickActions(onDownload, onDownloaded) }
        item { SystemSectionLabel("運作狀態") }
        if (mode == PatchMode.CONTAINER) item {
            ContainerEnvironmentStatusCard(containerStatus, containerChecking || busy, onSyncContainer)
        }
        item { SystemEnvironmentPanel(state, onCheckScope, onRequestRoot,
            if (mode == PatchMode.CONTAINER) onSyncContainer else onAuthorize,
            if (mode == PatchMode.CONTAINER) "同步遊戲" else loadAction) }

    }

    private fun LazyListScope.settings(
        onFolder: () -> Unit, onAbout: () -> Unit, onUpdate: () -> Unit,
        showUpdatePrompts: Boolean, onShowUpdatePrompts: (Boolean) -> Unit,
        onDisplay: () -> Unit, targetLanguage: OverrideLanguage,
        mode: PatchMode, applyProgress: ApplyProgress?, applying: Boolean, changingTargetLanguage: Boolean,
        activeScript: String, hasActive: Boolean, convertingActive: Boolean, onConversion: (TextConversion) -> Unit,
        fontName: String, hasCustomFont: Boolean, onLanguage: (OverrideLanguage) -> Unit,
        onFont: () -> Unit, onClearFont: () -> Unit, onImport: () -> Unit, onReset: () -> Unit
    ) {
        item { SectionLabel("漢化") }
        item {
            Card {
                OverlayDropdownPreference(
                    title = if (changingTargetLanguage) "正在切換覆蓋語言…" else "覆蓋語言文件",
                    modifier = PreferenceItemModifier,
                    enabled = !applying,
                    items = TranslationRepository.LANGUAGES.filter { mode.fullTranslation || it.id != "en" }.map { it.label },
                    selectedIndex = TranslationRepository.LANGUAGES.indexOf(targetLanguage).coerceAtLeast(0),
                    onSelectedIndexChange = { index -> TranslationRepository.LANGUAGES.getOrNull(index)?.let(onLanguage) }
                )
                if (changingTargetLanguage) {
                    SystemLanguageProgress(applyProgress)
                }
                if (mode.fullTranslation) {
                    SystemActiveConversion(activeScript,hasActive && !applying,onConversion)
                    if(convertingActive) SystemLanguageProgress(applyProgress)
                }
                ArrowPreference(modifier = PreferenceItemModifier, enabled = !applying, title = "匯入漢化包", last=!mode.fullTranslation, value = "ZIP 檔案", onClick = onImport)
                if (mode.fullTranslation) {
                    SystemSecondaryEntry("字型", value = if (hasCustomFont) "自訂" else "預設") {
                        if (hasCustomFont) Text(fontName, fontSize = 14.sp)
                        SystemSecondaryButton("選擇字型", onFont, Modifier.fillMaxWidth(), enabled=!applying)
                        if(hasCustomFont) com.lcpatch.SystemTextButton("移除自訂字型", onClearFont, enabled=!applying)
                    }
                }
            }
        }
        item { SectionLabel("應用程式") }
        item {
            Card {
                ArrowPreference(modifier = PreferenceItemModifier, title = "介面與顯示", summary = "深淺模式、底欄與模糊效果", onClick = onDisplay)
                SystemSecondaryEntry("診斷文件儲存位置", value=if(logs.selectedFolder()!=null) "已設定" else "未設定", last=false) {
                    SystemSecondaryButton("選擇儲存位置", onFolder, Modifier.fillMaxWidth())
                    if(logs.selectedFolder()!=null) com.lcpatch.SystemTextButton("改回預設暫存位置", onReset)
                }
                ArrowPreference(modifier = PreferenceItemModifier, title = "應用程式更新", summary = "更新渠道與檢查更新", onClick = onUpdate)
                SwitchPreference("顯示更新提示", checked = showUpdatePrompts, onCheckedChange = onShowUpdatePrompts)
                ArrowPreference(modifier = PreferenceItemModifier, title = "關於", last=true, summary = "版本與元件", onClick = onAbout)
            }
        }
    }

    private fun LazyListScope.displaySettings(
        themeMode: String,
        systemUiStyle: SystemUiStyle,
        onSystemUiStyle: (SystemUiStyle) -> Unit,
        navigationStyle: String,
        onNavigationStyle: (String) -> Unit,
        blurEnabled: Boolean,
        onBlurEnabled: (Boolean) -> Unit,
        hazeRendererEnabled: Boolean,
        onHazeRendererEnabled: (Boolean) -> Unit,
        onThemeMode: (String) -> Unit
    ) {
        item { SystemDisplaySettingsPanel(themeMode,systemUiStyle,onSystemUiStyle,navigationStyle,onNavigationStyle,
            blurEnabled,onBlurEnabled,hazeRendererEnabled,onHazeRendererEnabled,onThemeMode) }
    }

    private fun LazyListScope.logPage(events: List<LogEvent>) {
        item { SystemLogGuide(events.size,events.count { it.level=="ERROR" },events.count { it.level=="WARN" }) }
        groupLogEventsByDate(events,java.time.ZoneId.systemDefault()).forEach { group ->
            item { Box(Modifier.padding(top=20.dp,bottom=10.dp)) { SectionLabel(group.label) } }
            itemsIndexed(group.events) {index,event -> SystemLogRecord(event,index==0,index==group.events.lastIndex)}
        }
    }

    private fun LazyListScope.aboutPage(game: GameInfo) {
        item {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painter = painterResource(R.drawable.ic_launcher), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(96.dp).clip(CircleShape))
                Spacer(Modifier.height(14.dp))
                Text("LCPatch", fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(3.dp))
                Text("Limbus Company 漢化與字型修正", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 14.sp)
            }
        }
        item {
            Card(insideMargin=PaddingValues(18.dp)) {
                Detail("LCPatch 版本",BuildConfig.VERSION_NAME)
                Detail("遊戲版本",game.version.substringBefore(" ("))
            }
        }

        item {
            Card(insideMargin = PaddingValues(18.dp), colors = translucentAboutCardColors()) {
                Text("詳細資訊", style = MiuixTheme.textStyles.title2)
                Spacer(Modifier.height(10.dp))
                Detail("核心元件", "LSPosed API 102")
                Detail("介面風格", LocalSystemUiStyle.current.label)
                Detail("文字轉換", "opencc4j 1.14.0")
                Detail("目標架構", "arm64-v8a")
                Detail("儲存目錄", if (translations.patchMode() == PatchMode.ROOT_LSPOSED) "/sdcard/LCPatch" else "App 私有儲存空間")
            }
        }
        item {
            Card(insideMargin = PaddingValues(18.dp), colors = translucentAboutCardColors()) {
                Text("裝置資訊", style = MiuixTheme.textStyles.title2)
                Spacer(Modifier.height(8.dp))
                Detail("機型", "${Build.MANUFACTURER} ${Build.MODEL}")
                Detail("裝置", Build.DEVICE)
                Detail("系統版本", "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}")
                Detail("架構", Build.SUPPORTED_ABIS.joinToString())
            }
        }
        item { InfoCard("關於 LCPatch", "LCPatch 用於管理社群與自訂漢化、字型以及語言覆蓋設定。", translucent = true) }
        item { InfoCard("開放原始碼與致謝", "介面採用 compose-miuix-ui，LSPosed 整合採用 libxposed API 102，繁簡轉換採用 opencc4j。漢化內容與授權條款歸各翻譯組及原作者所有。", translucent = true) }
    }

    private fun LazyListScope.updatePage(
        updateChannel: String,onUpdateChannel: (String)->Unit,release: AppRelease?,checkError: String?,checkingUpdate: Boolean,
        updateProgress: TransferProgress?,updateReady: Boolean,checkUpdate: ()->Unit,downloadUpdate: ()->Unit,installUpdate: ()->Unit
    ) {
        item {
            val newer=release?.let {updates.isNewer(it.version,BuildConfig.VERSION_NAME)}==true
            val status=when {
                checkingUpdate -> "正在檢查更新…"
                checkError!=null -> checkError
                updateReady -> "新版 APK 已下載"
                newer -> "可更新至 ${release?.version}"
                release!=null -> "已是最新版本"
                else -> "正在準備檢查更新…"
            }
            SystemUpdateCard(BuildConfig.VERSION_NAME,updateChannel,status,release!=null && !newer && !checkingUpdate,
                updateProgress==null,onUpdateChannel) {
                when {
                    updateReady -> {Spacer(Modifier.height(16.dp));Button(installUpdate,Modifier.fillMaxWidth()) {Text("安裝更新")}}
                    newer -> {
                        Spacer(Modifier.height(12.dp))
                        if(release?.notes?.isNotBlank()==true) SystemSecondaryEntry("更新說明") {
                            Text(release.notes,Modifier.padding(horizontal=24.dp),fontSize=14.sp,lineHeight=22.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        ProgressActionButton(text=if(updateProgress==null) "下載更新" else progressDownloadLabel(updateProgress.total.takeIf {it>0}?.let {updateProgress.bytes.toFloat()/it}),
                            progress=updateProgress?.total?.takeIf {it>0}?.let {updateProgress.bytes.toFloat()/it},busy=updateProgress!=null,onClick=downloadUpdate)
                    }
                    checkError!=null -> {Spacer(Modifier.height(12.dp));TextButton("重試",checkUpdate)}
                }
            }
        }
    }

    private fun LazyListScope.onboardingPage(
        mode: PatchMode,
        containerStatus: ContainerStatus?, containerChecking: Boolean, onSyncContainer: () -> Unit,
        scopeStatus: String,
        rootStatus: String,
        onCheckScope: () -> Unit,
        onRequestRoot: () -> Unit,
        onDone: () -> Unit
    ) {
        if (mode == PatchMode.CONTAINER) {
            item { InfoCard("容器（免 Root）", "先在裝置安裝 Limbus Company，再同步至容器。下載並套用漢化後，請從 LCPatch 啟動容器遊戲。容器遊戲資料與原版獨立；此方式尚未完成實機驗證。") }
            item { ContainerEnvironmentStatusCard(containerStatus, containerChecking, onSyncContainer) }
        }
        if (!mode.fullTranslation) item { InfoCard("無 root 使用方式", "下載後直接套用漢化。Stellar 可在通知查看進度；需要再次套用時，等遊戲標題畫面顯示後點擊通知。") }
        if (mode == PatchMode.ROOT_LSPOSED) item { InfoCard("歡迎使用 LCPatch", "完成模組作用域與 Root 權限設定後，即可在 App 內下載並套用漢化。") }
        if (mode == PatchMode.ROOT_LSPOSED) item {
            Card(insideMargin = PaddingValues(18.dp)) {
                Text("1 · 模組作用域", style = MiuixTheme.textStyles.title2)
                Spacer(Modifier.height(6.dp))
                Text("檢查 LCPatch 模組與 Limbus Company 作用域，不會跳轉至其他 App。\n目前狀態：$scopeStatus", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(14.dp))
                Button(modifier = Modifier.fillMaxWidth(), onClick = onCheckScope) { Text("重新檢查") }
            }
        }
        if (mode == PatchMode.ROOT_LSPOSED) item {
            Card(insideMargin = PaddingValues(18.dp)) {
                Text("2 · Root 權限", style = MiuixTheme.textStyles.title2)
                Spacer(Modifier.height(6.dp))
                Text("檢查 LCPatch 是否能使用 Root 權限，不會開啟其他 App。\n目前狀態：$rootStatus", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                Spacer(Modifier.height(14.dp))
                Button(modifier = Modifier.fillMaxWidth(), enabled = rootStatus != "正在請求", onClick = onRequestRoot) { Text(if (rootStatus == "正在請求") "正在檢查…" else "檢查 Root 權限") }
            }
        }
        item {
            Button(modifier = Modifier.fillMaxWidth(), onClick = onDone) { Text("完成設定") }
            Spacer(Modifier.height(8.dp))
            if (mode == PatchMode.ROOT_LSPOSED) Text("若模組尚未回報狀態，可先完成設定；重新啟動遊戲後，概觀頁會自動更新。", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp)
        }
    }

    @Composable private fun Detail(label: String, value: String) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(label, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 13.sp)
            Text(value)
        }
        Spacer(Modifier.height(6.dp))
    }

    @Composable
    private fun ProgressActionButton(
        text: String,
        progress: Float? = null,
        busy: Boolean = false,
        enabled: Boolean = true,
        onClick: () -> Unit
    ) {
        SystemProgressActionButton(text, progress, busy, enabled, onClick)
    }

    @Composable private fun InfoCard(title: String, body: String, translucent: Boolean = false) {
        Card(insideMargin=PaddingValues(20.dp)) {
            Text(title,fontSize=16.sp,lineHeight=24.sp,fontWeight=FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            Text(body,fontSize=14.sp,lineHeight=22.sp,color=MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }

    @Composable private fun translucentAboutCardColors() = CardDefaults.defaultColors(
        color = MiuixTheme.colorScheme.surfaceContainer
    )

    @Composable private fun SectionLabel(text: String) = SystemSectionLabel(text)

    @Composable private fun LogCard(event: LogEvent) = SystemLogEntry(event)

    private fun gameInfo(): GameInfo = try {
        val value = packageManager.getPackageInfo(LogProvider.GAME, 0)
        GameInfo(true, "${value.versionName} (${value.longVersionCode})", value.longVersionCode)
    } catch (_: Exception) { GameInfo(false, "無法讀取", -1L) }

    private fun contentName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) return cursor.getString(0) ?: "file"
        }
        return uri.lastPathSegment ?: "file"
    }

    private fun launchGame() {
        check(translations.patchMode() != PatchMode.CONTAINER) { "容器遊戲必須透過 ContainerRuntimeManager 啟動" }
        Thread({
            val prepared = runCatching { translations.prepareGameLaunch() }.getOrDefault(false)
            if (!prepared) LogRepository.append(this, "ERROR", "game.prepare_failed", "啟動前無法同步漢化；將以遊戲現有文件啟動")
            Thread.sleep(350)
            runOnUiThread {
                try { startActivity(packageManager.getLaunchIntentForPackage(LogProvider.GAME) ?: throw ActivityNotFoundException()) }
                catch (_: ActivityNotFoundException) { LogRepository.append(this, "ERROR", "game.missing", "找不到遊戲啟動入口") }
            }
        }, "LCPatch-game-restart").start()
    }

    private fun requestRoot(): Boolean {
        val result = RootShell.run("id -u", timeoutMs = 15_000L)
        return result.success && result.output.lineSequence().any { it.trim() == "0" }
    }

    private fun LazyListScope.downloadPage(
        entries: List<TranslationEntry>, downloaded: List<DownloadedTranslation>, loading: Boolean, error: String?, transfer: TransferProgress?,
        applyProgress: ApplyProgress?, applying: Boolean, activeEntryKey: String?,
        refresh: () -> Unit, install: (TranslationEntry) -> Unit
    ) {
        if (error != null) item {
            Card(insideMargin = PaddingValues(18.dp)) {
                Text(error, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                TextButton(text = "重試", enabled = !loading && !applying, onClick = refresh)
            }
        }
        if (!loading && error == null && entries.isEmpty()) item { InfoCard("目前沒有可用漢化", "下拉可重新取得漢化資源。") }
        items(entries) { entry ->
            SystemDownloadEntry(entry) {
                val ownsTask = activeEntryKey == entry.url
                val downloading = ownsTask && transfer?.finished == false && applyProgress == null && !applying
                val downloadFraction = transfer?.let { value ->
                    value.total.takeIf { it > 0 }?.let { (value.bytes.toFloat() / it).coerceIn(0f, 1f) }
                }
                val fraction = when {
                    downloading -> downloadFraction
                    ownsTask -> applyProgress?.fraction
                    else -> null
                }
                val label = when {
                    !ownsTask -> downloadPackAction(entry, downloaded.firstOrNull { it.name == safePackName(entry.name) })
                    downloading -> progressDownloadLabel(downloadFraction)
                    applyProgress != null -> formatApplyProgress(applyProgress)
                    else -> "等待套用…"
                }
                ProgressActionButton(label, fraction, busy = ownsTask,
                    enabled = activeEntryKey == null && !applying, onClick = { install(entry) })
            }
        }
    }

    private fun LazyListScope.downloadedPage(
        entries: List<DownloadedTranslation>, applying: Boolean, activeName: String, activePath: String?,
        processingPath: String?, applyProgress: ApplyProgress?,
        installedVersion: String?, onApply: (DownloadedTranslation) -> Unit,
        deleteMode: Boolean, selectedForDeletion: Set<String>, onToggleDelete: (String) -> Unit
    ) {
        if (entries.isEmpty()) item { InfoCard("尚無已下載漢化", "請先從「下載漢化」取得漢化包。") }
        items(entries, key = { it.path }) { entry ->
            SystemDownloadedPackCard(
                entry.name, entry.version, applied = isCurrentPack(entry, activePath, activeName, installedVersion),
                checked = entry.path in selectedForDeletion, enabled = !applying, batchMode = deleteMode,
                workProgress = if (entry.path == processingPath)
                    applyProgress ?: ApplyProgress("正在準備漢化", 0, 0) else null,
                onToggle = { onToggleDelete(entry.path) }, onApply = { onApply(entry) }
            )
        }
    }

}

private data class GameInfo(val installed: Boolean, val version: String, val versionCode: Long)
private fun progressDownloadLabel(progress: Float?): String =
    progress?.let { "正在下載 ${(it.coerceIn(0f, 1f) * 100).roundToInt()}%" } ?: "正在下載…"


private fun formatBytes(value: Long): String = when {
    value < 1024 -> "$value B"
    value < 1024 * 1024 -> "%.1f KB".format(value / 1024.0)
    else -> "%.1f MB".format(value / 1024.0 / 1024.0)
}
