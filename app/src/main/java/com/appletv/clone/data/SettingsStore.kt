package com.appletv.clone.data

import android.content.Context
import android.net.ConnectivityManager

/** Device preferences that playback and downloads read directly. */
object SettingsStore {
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("app_settings", Context.MODE_PRIVATE)

    fun speed(c: Context) = prefs(c).getFloat("speed", 1f)
    fun setSpeed(c: Context, v: Float) = prefs(c).edit().putFloat("speed", v).apply()
    fun audioLanguage(c: Context) = prefs(c).getString("audio", "").orEmpty()
    fun setAudioLanguage(c: Context, v: String) = prefs(c).edit().putString("audio", v).apply()
    fun quality(c: Context) = prefs(c).getString("quality", "1080p").orEmpty()
    fun setQuality(c: Context, v: String) = prefs(c).edit().putString("quality", v).apply()
    fun wifiOnly(c: Context) = prefs(c).getBoolean("wifi_only", false)
    fun setWifiOnly(c: Context, v: Boolean) = prefs(c).edit().putBoolean("wifi_only", v).apply()

    fun location(c: Context) = prefs(c).getString("location", "downloads").orEmpty()
    fun setLocation(c: Context, v: String) = prefs(c).edit().putString("location", v).apply()

    fun customFolderUri(c: Context) = prefs(c).getString("custom_folder_uri", "").orEmpty()
    fun setCustomFolderUri(c: Context, v: String) = prefs(c).edit().putString("custom_folder_uri", v).apply()

    fun customFolderLabel(c: Context) = prefs(c).getString("custom_folder_label", "").orEmpty()
    fun setCustomFolderLabel(c: Context, v: String) = prefs(c).edit().putString("custom_folder_label", v).apply()

    /** True when the Wi-Fi only setting forbids downloading right now. */
    fun blockedByWifiOnly(c: Context): Boolean =
        wifiOnly(c) && c.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true
}
