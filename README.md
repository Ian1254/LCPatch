# LCPatch

Limbus Company 的 Android 漢化管理器，支援 Android 9 以上的 ARM64 裝置。

[下載正式版 APK](https://github.com/Ian1254/LCPatch/releases/latest) · [所有版本](https://github.com/Ian1254/LCPatch/releases)

## 無 Root

1. 透過 ADB 或無線偵錯啟動 [Stellar](https://github.com/roro2239/Stellar/releases/latest)，開啟「Shizuku 相容層」。
2. 在遊戲選擇日文或韓文，下載對應語言資源。
3. 在 LCPatch 選擇「無 Root」，到「概觀 → Stellar 與權限」完成[授權](docs/stellar-backend.md)。
4. 在「設定 → 漢化 → 覆蓋語言文件」選擇與遊戲相同的語言。
5. 下載[無 Root 漢化包](https://github.com/pzwboy/LocalizeLimbusCompanyForAndroid)，或匯入含 `Localize/jp` 或 `Localize/kr` 的 ZIP。

請先完成大型遊戲更新，再從 LCPatch「概觀」點「啟動遊戲」。點遊戲標題畫面開始，若提示下載語言檔，請確認下載。只停在標題畫面不會觸發更新。

- **Android 11 以上、日本語**：保持螢幕解鎖，留在遊戲畫面。解壓期間會暫時切回 LCPatch，等語言檔更新穩定並套用完畢後，自動返回原本的遊戲。不必點通知或手動切換。若切走、鎖屏或系統無法確認原任務，請查看 LCPatch 的結果提示；若已套用但沒有自動返回，請從最近使用的應用程式切回原遊戲，不要重開。
- **Android 9、10 或韓語**：解壓時點進度通知或從最近使用的應用程式切回 LCPatch。套用完成後，再切回原本的遊戲。

## Root ＋ LSPosed

1. 在支援 libxposed API 102 的 LSPosed 啟用 LCPatch，將作用域設為 Limbus Company。
2. 在 LCPatch 選擇「Root ＋ LSPosed」，到「概觀 → 環境與權限」確認作用域並授予 Root 權限。
3. 選擇零協會、OurPlay 神人漢化或自訂漢化包，套用後啟動遊戲。

「設定 → 漢化」可切換繁簡、選擇自訂字型及覆蓋語言。切換運作模式前，請先停用目前的 Root 漢化。

## 漢化包管理

- 從「設定 → 漢化 → 匯入漢化包」選擇 ZIP。
- 到「已下載漢化」查看版本、套用或刪除漢化包。刪除下載包會保留遊戲內已套用的內容。
- Root 模式下，若已下載較新版本，可在概觀點「套用已下載更新」。

## 日誌

在「日誌」右上角選單分享或儲存診斷文件。儲存位置可在「設定 → 應用程式 → 診斷文件儲存位置」指定，預設為 App 暫存區。

回報問題時請附上 LCPatch 版本、遊戲版本、運作模式、重現步驟及診斷文件。

## 授權

LCPatch 採 [Apache License 2.0](LICENSE)。第三方元件授權見 [NOTICE](NOTICE)。

內建字型以 Sarasa Gothic SC Bold 為基礎，採 SIL Open Font License 1.1。LCPatch PUA 映射採 CC0 1.0。遊戲圖像與第三方翻譯的權利歸各權利人所有。
