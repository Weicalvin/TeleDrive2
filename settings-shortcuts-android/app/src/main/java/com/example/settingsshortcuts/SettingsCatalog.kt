package com.example.settingsshortcuts

/**
 * One entry in the catalog.
 * [action] is an implicit Settings intent action (android.settings.*).
 * Entries whose action is not handled by the current device are hidden at runtime.
 */
data class SettingItem(
    val title: String,
    val action: String,
    /** True for the special entry that flips USB debugging instead of opening a page. */
    val isAdbToggle: Boolean = false,
)

object SettingsCatalog {

    private const val S = "android.settings."

    val items: List<SettingItem> = listOf(
        SettingItem("系統設定首頁", S + "SETTINGS"),
        SettingItem("Wi-Fi", S + "WIFI_SETTINGS"),
        SettingItem("藍牙", S + "BLUETOOTH_SETTINGS"),
        SettingItem("飛航模式", S + "AIRPLANE_MODE_SETTINGS"),
        SettingItem("無線與網路", S + "WIRELESS_SETTINGS"),
        SettingItem("行動網路營運商", S + "NETWORK_OPERATOR_SETTINGS"),
        SettingItem("資料漫遊", S + "DATA_ROAMING_SETTINGS"),
        SettingItem("熱點與網路分享", S + "TETHER_SETTINGS"),
        SettingItem("VPN", S + "VPN_SETTINGS"),
        SettingItem("私人 DNS", S + "PRIVATE_DNS_SETTINGS"),
        SettingItem("投放", S + "CAST_SETTINGS"),
        SettingItem("NFC", S + "NFC_SETTINGS"),
        SettingItem("NFC 付款", S + "NFC_PAYMENT_SETTINGS"),
        SettingItem("顯示", S + "DISPLAY_SETTINGS"),
        SettingItem("夜間模式", S + "NIGHT_DISPLAY_SETTINGS"),
        SettingItem("桌布", S + "WALLPAPER_SETTINGS"),
        SettingItem("螢幕保護程式", S + "DREAM_SETTINGS"),
        SettingItem("聲音", S + "SOUND_SETTINGS"),
        SettingItem("勿擾模式", S + "ZEN_MODE_SETTINGS"),
        SettingItem("通知", S + "NOTIFICATION_SETTINGS"),
        SettingItem("電池", S + "BATTERY_SAVER_SETTINGS"),
        SettingItem("忽略電池最佳化", S + "IGNORE_BATTERY_OPTIMIZATION_SETTINGS"),
        SettingItem("位置", S + "LOCATION_SOURCE_SETTINGS"),
        SettingItem("安全性", S + "SECURITY_SETTINGS"),
        SettingItem("隱私權", S + "PRIVACY_SETTINGS"),
        SettingItem("應用程式", S + "MANAGE_ALL_APPLICATIONS_SETTINGS"),
        SettingItem("預設應用程式", S + "MANAGE_DEFAULT_APPS_SETTINGS"),
        SettingItem("使用情況存取", S + "USAGE_ACCESS_SETTINGS"),
        SettingItem("修改系統設定權限", S + "MANAGE_WRITE_SETTINGS"),
        SettingItem("無障礙", S + "ACCESSIBILITY_SETTINGS"),
        SettingItem("字幕", S + "CAPTIONING_SETTINGS"),
        SettingItem("儲存空間", S + "INTERNAL_STORAGE_SETTINGS"),
        SettingItem("語言與地區", S + "LOCALE_SETTINGS"),
        SettingItem("輸入法", S + "INPUT_METHOD_SETTINGS"),
        SettingItem("日期與時間", S + "DATE_SETTINGS"),
        SettingItem("帳戶與同步", S + "SYNC_SETTINGS"),
        SettingItem("新增帳戶", S + "ADD_ACCOUNT_SETTINGS"),
        SettingItem("列印", S + "PRINT_SETTINGS"),
        SettingItem("預設桌面", S + "HOME_SETTINGS"),
        SettingItem("關於手機", S + "DEVICE_INFO_SETTINGS"),
        SettingItem("開發人員選項", S + "APPLICATION_DEVELOPMENT_SETTINGS"),
        SettingItem("USB 偵錯（開啟開發人員選項）", S + "APPLICATION_DEVELOPMENT_SETTINGS"),
        SettingItem("USB 偵錯開關", S + "APPLICATION_DEVELOPMENT_SETTINGS", isAdbToggle = true),
    )
}
