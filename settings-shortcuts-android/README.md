# SettingsShortcuts（Android）

把 Android 系統設定的各個頁面（以及 USB 偵錯開關）做成桌面捷徑。

## 功能
- 開啟 App 後列出系統設定頁面，**點一下**就送出「加到桌面」要求。
- **長按**項目可直接開啟該設定頁，不建立捷徑。
- **USB 偵錯開關**：桌面捷徑點一下即切換 USB 偵錯（ADB）開/關。

## 需要的權限（只有 USB 偵錯開關需要）
一般 App 無法自行修改 `Settings.Global.ADB_ENABLED`。請用電腦執行一次：

```
adb shell pm grant com.example.settingsshortcuts android.permission.WRITE_SECURE_SETTINGS
```

未授權時，開關會顯示提示訊息，其餘捷徑不受影響。

## 限制
- Android **沒有公開 API 可列出所有設定**，因此清單是手動整理的 `android.settings.*` 動作。
  App 會在執行時過濾掉該手機上不存在的頁面；要新增項目，請在 `SettingsCatalog.kt` 加一行，並同步在 `AndroidManifest.xml` 的 `<queries>` 補上對應 action。
- 「飛航模式」「Wi‑Fi」等**開關**只能開啟設定頁，不能直接切換（系統不允許一般 App 切換，需要特權）。只有 USB 偵錯開關例外，因為它可透過 `WRITE_SECURE_SETTINGS` 寫入。
- 桌面捷徑需要啟動器（Launcher）支援「固定捷徑」（Android 8.0 以上多數桌面都支援）。
- 各廠牌手機的設定頁動作名稱可能略有不同，找不到的頁面會被自動隱藏。

## 建置
1. 用 Android Studio 開啟 `settings-shortcuts-android/` 資料夾（Android Studio 會自動產生 Gradle Wrapper）。
2. 建置並安裝到手機（minSdk 26、targetSdk 35）。

本資料夾尚未產生 Gradle Wrapper 與 `local.properties`（需要本機的 Android SDK 路徑），請在 Android Studio 中同步。
