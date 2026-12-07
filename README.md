# 火腿啟動器（HamLauncher）

一個針對低記憶體、電子紙 Android 閱讀器與實體按鍵裝置調整的簡潔 launcher。

本專案是從 [Saranomy/NoLauncher](https://github.com/Saranomy/NoLauncher) 延伸的個人化版本，加入 Bookspad、momoBOOK 與 Android 12 實體按鍵使用情境所需的功能。它比較適合作為「客製化電子紙閱讀器 launcher」的參考程式，不是通用型商業 launcher。

## 功能

- Material 3 主畫面與 App 網格。
- App 隱藏、排序、搜尋與自訂標題。
- 主畫面少於 15 個 App 時，依目前頁面的列數自動平均拉高按鈕，填滿可用畫面。
- 旋轉按鈕：依 Bookspad 的裝置基準，在系統 `270` 與 `0` 之間切換。
- F1 長按：呼叫 Bookspad 的快速設定開關流程，觸發電子紙重整。
- F2 長按：開啟 Android 輸入法選單。
- F1–F4 的短按翻頁與長按全域按鍵處理。
- 可選的 AccessibilityService，用於跨 App 接收實體按鍵。
- 內建隱形輸入法服務，協助 Android 12 顯示輸入法選單。
- 公開版不包含任何未確認授權的 momoBOOK Reader 圖示；個人版本可自行加入裝置圖示。

## 按鍵行為

啟用「火腿啟動器按鍵控制」無障礙服務後，預設行為如下：

| 按鍵 | 短按 | 長按 |
|---|---|---|
| F1 | 音量增加／主畫面上一頁 | 重整電子紙畫面 |
| F2 | 音量減少／主畫面下一頁 | 輸入法選單 |
| F3 | 音量增加／主畫面上一頁 | 最近使用的 App |
| F4 | 音量減少／主畫面下一頁 | Home |

實際短按行為會受到裝置韌體、目前 App 與 App 的翻頁設定影響。Android 一般 App 不能任意向其他前景 App 注入真正的音量 `KeyEvent`，因此跨 App 的按鍵轉送可能仍受 Android 或廠商韌體限制。

## 安裝與權限

安裝後：

1. 將「火腿啟動器」設為預設 Home／Launcher。
2. 到「設定 → 無障礙」啟用「火腿啟動器按鍵控制」。
3. 第一次使用旋轉按鈕時，允許修改系統設定。
4. 若要使用 F2 輸入法選單，請在系統輸入法設定中啟用「火腿啟動器按鍵輸入」。

AccessibilityService 用於接收實體按鍵與執行全域操作；`WRITE_SETTINGS` 用於裝置全域方向切換；`QUERY_ALL_PACKAGES` 用於列出可啟動的 App；刪除 App 的權限只在長按 App 按鈕時使用。

## 從原始碼建置

需求：JDK 17、Android SDK Platform 34、Android SDK Build Tools 34.0.0，以及可使用 Gradle Wrapper。

```bash
./gradlew :app:assembleDebug
```

輸出檔為 `app/build/outputs/apk/debug/app-debug.apk`。安裝到已連線的裝置：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## 裝置相容性與限制

- 目前的旋轉數值是針對 Bookspad 的廠商顯示基準，不應直接套用到所有 Android 裝置。
- F1/F2 的全域功能依賴 AccessibilityService；螢幕關閉、通話中或廠商限制可能讓按鍵事件無法送達。
- momoBOOK Reader 的圖示替換屬於個人版本客製化，不代表所有 momoBOOK 版本都有相同套件名稱或 App 標籤。
- 本專案沒有網路權限，也沒有內建帳號、分析或遙測功能；但啟用無障礙服務仍代表使用者授予它接收指定系統事件與執行全域操作的能力。
- 請只在自己擁有或獲得授權的裝置上使用；解鎖 bootloader、root、修改韌體與繞過裝置限制不在本專案授權範圍內。

## 參考來源與授權

程式碼與文件來源整理在 [`REFERENCES.md`](REFERENCES.md)。目前版本沿用原始專案的 Apache License 2.0；再發布時請保留 [`LICENSE`](LICENSE)、原作者聲明與修改說明。

公開版本刻意不包含使用者提供的 momoBOOK Reader 圖示，避免在沒有著作權或再發布授權時散布該素材。若要製作個人 APK，請只在自己擁有或獲得授權的素材下加入圖示。

## License

除另有註明外，本專案依 [Apache License 2.0](LICENSE) 發布。這不是法律意見；若要商用或大量公開散布，請確認所有程式碼、圖片、商標與第三方依賴的授權條件。
