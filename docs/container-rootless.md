# 容器（免 Root）

此模式將已安裝的 Limbus Company 匯入內建 VirtualApp，在虛擬遊戲程序載入 LCPatch 原生核心。無須 Root、LSPosed 或 Stellar。它與「無 Root（Stellar）」使用不同的遊戲資料與套用後端。

## 使用流程

1. 在裝置安裝官方 Limbus Company，等候遊戲及其 split APK 更新完成。
2. 在 LCPatch 的設定或引導頁選擇「容器（免 Root）」。離開已啟用漢化的 Root／容器模式前，先在概觀停用漢化。
3. 在概觀的「容器與遊戲」按「同步遊戲」，確認引擎、遊戲匯入與原生函式庫部署狀態。
4. 下載零協會／OurPlay 漢化，或匯入本地 ZIP。容器模式支援 PUA、劇情角色名稱補齊、繁簡轉換、自訂 TTF／OTF 字型，以及 jp／kr／en 覆蓋。遊戲內仍須選擇對應語言並完成資源下載。
5. 從 LCPatch 概觀按「啟動遊戲」。它啟動容器內遊戲，不會啟動桌面上的原版遊戲，也不會建立 Stellar 待套用通知。

遊戲更新後可再次同步；同版本 APK 內容或安裝路徑變更也會觸發同步。同步、套用與停用會停止容器遊戲，請先完成存檔。同步不複製原版帳號資料或遊戲快取，也不刪除容器既有遊戲資料。

## 架構與 split APK

`ModernApp.attachBaseContext` 在各進程執行 `VirtualCore.startup`；`onCreate` 初始化 VirtualCore。CrashDiagnostics、runtime 遷移與 Xposed 服務僅由宿主主進程啟動。引擎失敗會記入 `ContainerEngineHealth`，不應阻擋其他兩種模式使用。

`ContainerRuntimeManager` 從系統 PackageManager 取得 base 與所有 split APK，使用版本、更新時間、來源路徑及完整內容 SHA-256 判斷新鮮度。同步前後再次比對來源，更新途中不發布成功 receipt。

VirtualApp 的 `VAppManagerService` 在 `useSourceLocationApk=true` 時設定 `MODE_APP_USE_OUTSIDE_APK`。`PackageParserEx.initApplicationAsUser` 每次產生 ApplicationInfo 都透過未 hook 的系統 PackageManager 補入 `splitNames`、`splitSourceDirs` 與 `splitPublicSourceDirs`，所以傳入 base APK 即可，無須逐一安裝 split。LCPatch 仍會核對 base 與完整 split 集合，正規化路徑並忽略排列順序，避免別名與順序造成誤報。若系統來源不可讀或遊戲更新尚未完成，同步會失敗並保留重試狀態。

`ContainerNativeLibraries` 從整組 APK 擷取 arm64 函式庫，要求含有 `libunity.so`、`libil2cpp.so`，校驗檔名、大小與 CRC；拒絕同名覆蓋。校驗完成後原子替換 VirtualApp 的遊戲 lib 目錄。

## 核心注入與資料位置

遊戲主程序建立 Application 後，`ContainerVirtualConfig.onLimbusApplicationCreated` 確認包名與已準備的 runtime，設定：

- `LCPATCH_RUNTIME_DIR=<宿主 filesDir>/container-runtime/Localize/cn`
- `LCPATCH_LOG_FILE=<宿主 filesDir>/container-runtime/lcpatch-native.log`

然後以 `System.load` 載入宿主 `nativeLibraryDir/liblcpatch_core.so`。核心從 runtime 讀取文字索引與 `ChineseFont.ttf`，並使用實際目錄防止遞迴重導向。環境變數未設定或為空時保留原本 Root 路徑。

以下路徑均相對於宿主 App 的私有 `filesDir`（一般為 `/data/user/0/com.lcpatch/files/`）：

| 內容 | 位置 |
| --- | --- |
| 已下載並解壓的漢化 | `container-runtime/packs/<名稱>/` |
| 下載與處理暫存 | `container-runtime/downloads/`、`container-runtime/staging/` |
| 活躍 runtime／字型 | `container-runtime/Localize/cn/`、其下的 `ChineseFont.ttf` |
| 停用備份 | `container-runtime/Localize/.lcpatch-cn-disabled/` |
| 自訂字型來源 | `container-runtime/custom-font.ttf` 或 `.otf` |
| 原生記錄 | `container-runtime/lcpatch-native.log` |
| 遊戲來源 receipt | `container-runtime/.game-source` |

漢化發布使用同檔案系統的 staging／backup 與原子 rename，並在操作鎖內停止遊戲，避免與啟動交錯。容器設定以 `container_` 前綴分開保存；`patch_mode` 從舊 `root_mode` 向後相容遷移。診斷會讀取私有原生記錄。Android 11 以上也會將系統記錄的容器程序退出原因加入 App 日誌，兩者都無需 Root 或 Stellar。

## 已知限制與驗證範圍

- 尚未完成實機容器啟動、文字／字型顯示、登入與更新回歸驗證。編譯、Lint 與單元測試通過不代表所有裝置可運行。
- 僅支援 Android 9／API 28 以上的 ARM64，且以 Limbus Company 為目標；不提供一般 APK 匯入功能。
- 本專案未隨此模式加入 microG 或容器內 Google Play services。Google 登入、Play Integrity、付款及雲端存檔相容性均待驗證，不能假設會沿用原版的登入狀態。
- 原生核心與引擎以 16KB ELF 對齊建置；16KB 裝置仍需驗證 VirtualApp、遊戲原生庫與遊戲保護機制的實際相容性。
- 核心保留遊戲版本／signature 驗證。未知或不符合預期的遊戲版本可能不會啟用重導向；更新遊戲後需重新確認效果。
- 容器與宿主共用 Android UID，屬於相容層，不是作業系統提供的安全隔離邊界。清除或解除安裝 LCPatch 會移除私有漢化及容器資料。
- VirtualApp 上游缺少根層級授權檔，匯入來源與各檔案授權聲明見 [NOTICE](../NOTICE) 及 `third_party/virtualapp-upstream/UPSTREAM.txt`。

建議實機依序驗證首次匯入（含 split）、未套用時啟動、三種覆蓋語言、繁簡轉換及自訂字型、停用／重新啟用、容器帳號與存檔隔離、同版本 APK 更新、引擎失敗時其他模式正常啟動，以及 4KB／16KB 裝置。測試前先透過遊戲官方機制確認帳號與存檔可復原。
