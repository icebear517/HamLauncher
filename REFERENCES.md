# 參考程式碼與技術來源

本文件區分「直接延伸的原始專案」、「官方 API／框架文件」與「本專案自行實作的裝置客製化」。

## 原始專案

- [Saranomy/NoLauncher](https://github.com/Saranomy/NoLauncher)：本專案的起始 launcher 專案與原始 App 架構。
- 原始專案標示為 Apache License 2.0；本專案保留根目錄 [`LICENSE`](LICENSE)，並在修改後繼續提供來源與修改說明。

## Android 官方技術文件

- [AccessibilityService](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)：接收指定硬體按鍵、執行 Home／返回／最近使用 App 等全域操作。
- [AccessibilityService.GLOBAL_ACTION_*](https://developer.android.com/reference/android/accessibilityservice/AccessibilityService)：全域 Home、返回、最近使用 App 與通知／快速設定操作。
- [Settings.System](https://developer.android.com/reference/android/provider/Settings.System)：讀寫系統旋轉值與相關系統設定。
- [Activity.setRequestedOrientation](https://developer.android.com/reference/android/app/Activity#setRequestedOrientation(int))：Activity 方向設定的官方限制說明。
- [Jetpack Compose LazyVerticalGrid](https://developer.android.com/develop/ui/compose/lists)：App 網格 UI 的官方 Compose 文件。
- [InputMethodManager](https://developer.android.com/reference/android/view/inputmethod/InputMethodManager)：Android 輸入法選單與輸入法相關 API。

## AndroidX、Compose 與建置工具

版本與依賴宣告在 [`app/build.gradle`](app/build.gradle)。目前使用 AndroidX、Activity Compose、Jetpack Compose Material 3、Kotlin Gradle Plugin 與 Android Gradle Plugin。這些依賴應依各自套件附帶的授權與 NOTICE 條款使用；AndroidX／Jetpack 的總覽可參考 [AndroidX overview](https://developer.android.com/jetpack/androidx)。

## 按鍵功能的實作來源

- F1/F2 的行為是依使用者裝置需求重新實作的 Android AccessibilityService 與 InputMethodService。
- [KeyMapper](https://github.com/keymapperorg/KeyMapper) 是本專案在硬體按鍵重映射、長按觸發與 AccessibilityService 使用情境上的行為參考。
- KeyMapper 採 GPL-3.0；本專案沒有複製或嵌入 KeyMapper 的原始碼、圖片或 Gradle 依賴。這裡的按鍵服務是使用 Android 公開 API 自行實作。
- Bookspad 的畫面重整是依使用者實際操作流程，以開啟／關閉快速設定的方式觸發，並非使用未公開的廠商 SDK。

## 圖示

- `ic_screen_rotation.xml` 是本專案的向量圖示。

## 再發布檢查清單

1. 保留 [`LICENSE`](LICENSE) 與原始專案的著作權、授權、NOTICE 聲明。
2. 在修改檔案或 release notes 中說明本專案做了哪些修改。
3. 不要提交未確認授權的圖片、字型、商標素材或個人 APK。
4. 不要提交個人 APK、裝置備份、`local.properties`、簽署金鑰或含個資的 log。
5. 重新檢查 AndroidX、Compose、Gradle 與其他新增依賴的授權文件。
