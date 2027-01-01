package com.appletv.clone.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Mirrors Apple TV's BagProvider dynamic configuration using SharedPreferences.
 * Sensitive credentials (authToken, apiKey, userEmail) use EncryptedSharedPreferences.
 */
class ApiConfig(context: Context) {
    private val prefs = context.getSharedPreferences("appletv_api_config", Context.MODE_PRIVATE)
    private val securePrefs: SharedPreferences = secure(context.applicationContext)

    var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL)?.trimEnd('/').orEmpty()
        set(value) {
            prefs.edit().putString(KEY_BASE_URL, value.trim().trimEnd('/')).apply()
        }

    var apiKey: String
        get() = securePrefs.getString(KEY_API_KEY, "").orEmpty()
        set(value) {
            securePrefs.edit().putString(KEY_API_KEY, value.trim()).apply()
        }

    var onboardingComplete: Boolean
        get() = prefs.getBoolean(KEY_ONBOARDING_COMPLETE, false)
        set(value) {
            prefs.edit().putBoolean(KEY_ONBOARDING_COMPLETE, value).apply()
        }

    var userEmail: String
        get() = securePrefs.getString(KEY_USER_EMAIL, "").orEmpty()
        set(value) {
            securePrefs.edit().putString(KEY_USER_EMAIL, value.trim()).apply()
        }

    var profileName: String
        get() = prefs.getString(KEY_PROFILE_NAME, "Account").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_PROFILE_NAME, value.trim()).apply()
        }

    var profilePhotoUri: String
        get() = prefs.getString(KEY_PROFILE_PHOTO_URI, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_PROFILE_PHOTO_URI, value.trim()).apply()
        }

    var avatarIndex: Int
        get() = prefs.getInt(KEY_AVATAR_INDEX, 0)
        set(value) {
            prefs.edit().putInt(KEY_AVATAR_INDEX, value).apply()
        }

    var watchlistIds: Set<String>
        get() = prefs.getStringSet(KEY_WATCHLIST_IDS, emptySet())?.toSet().orEmpty()
        set(value) {
            prefs.edit().putStringSet(KEY_WATCHLIST_IDS, value).apply()
        }

    var downloadPath: String
        get() = prefs.getString(KEY_DOWNLOAD_PATH, "Movies (Default)").orEmpty().ifBlank { "Movies (Default)" }
        set(value) {
            prefs.edit().putString(KEY_DOWNLOAD_PATH, value.trim()).apply()
        }

    var notifNewReleases: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_NEW_RELEASES, true)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIF_NEW_RELEASES, value).apply()
        }

    var notifReminders: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_REMINDERS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIF_REMINDERS, value).apply()
        }

    var notifDownloads: Boolean
        get() = prefs.getBoolean(KEY_NOTIF_DOWNLOADS, true)
        set(value) {
            prefs.edit().putBoolean(KEY_NOTIF_DOWNLOADS, value).apply()
        }

    var authToken: String
        get() = securePrefs.getString(KEY_AUTH_TOKEN, "").orEmpty()
        set(value) {
            securePrefs.edit().putString(KEY_AUTH_TOKEN, value.trim()).apply()
        }

    var pendingEmail: String
        get() = securePrefs.getString(KEY_PENDING_EMAIL, "").orEmpty()
        set(value) {
            securePrefs.edit().putString(KEY_PENDING_EMAIL, value.trim()).apply()
        }

    var pendingPassword: String
        get() = securePrefs.getString(KEY_PENDING_PASSWORD, "").orEmpty()
        set(value) {
            securePrefs.edit().putString(KEY_PENDING_PASSWORD, value).apply()
        }

    var pendingStatus: String
        get() = prefs.getString(KEY_PENDING_STATUS, "").orEmpty()
        set(value) {
            prefs.edit().putString(KEY_PENDING_STATUS, value.trim()).apply()
        }

    fun clearPendingApproval() {
        securePrefs.edit()
            .remove(KEY_PENDING_EMAIL)
            .remove(KEY_PENDING_PASSWORD)
            .apply()
        prefs.edit().remove(KEY_PENDING_STATUS).apply()
    }

    fun healthUrl(): String = "$baseUrl/ping"
    fun catalogUrl(): String = "$baseUrl/tg-stream/catalog"
    fun upcomingUrl(region: String = "IN"): String = "$baseUrl/tg-stream/upcoming?region=$region"
    fun loginUrl(): String = "$baseUrl/tg-stream/auth/login"
    fun registerUrl(): String = "$baseUrl/tg-stream/auth/register"
    fun streamUrl(chatId: Long, messageId: Long): String {
        if (com.appletv.clone.nativebridge.LocalStreamEngine.isAvailable()) {
            return com.appletv.clone.nativebridge.LocalStreamEngine.localStreamUrl(chatId, messageId)
        }
        val base = "$baseUrl/tg-stream/stream/$chatId/$messageId/video.mp4"
        val tok = authToken.trim()
        return if (tok.isNotEmpty()) "$base?token=${java.net.URLEncoder.encode(tok, "UTF-8")}" else base
    }

    companion object {
        @Volatile private var cachedSecure: SharedPreferences? = null

        private fun secure(context: Context): SharedPreferences = cachedSecure ?: synchronized(this) {
            cachedSecure ?: runCatching {
                EncryptedSharedPreferences.create(
                    context,
                    "appletv_secure_config",
                    MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
                )
            }.getOrElse { throw IllegalStateException("EncryptedSharedPreferences initialization failed", it) }
                .also { cachedSecure = it }
        }

        const val DEFAULT_BASE_URL = "https://vwihqhipirvimawvjpnr.supabase.co/functions/v1/api"
        private const val KEY_BASE_URL = "base_url"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_ONBOARDING_COMPLETE = "onboarding_complete"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_PROFILE_NAME = "profile_name"
        private const val KEY_PROFILE_PHOTO_URI = "profile_photo_uri"
        private const val KEY_AVATAR_INDEX = "avatar_index"
        private const val KEY_WATCHLIST_IDS = "watchlist_ids"
        private const val KEY_DOWNLOAD_PATH = "download_path"
        private const val KEY_NOTIF_NEW_RELEASES = "notif_new_releases"
        private const val KEY_NOTIF_REMINDERS = "notif_reminders"
        private const val KEY_NOTIF_DOWNLOADS = "notif_downloads"
        private const val KEY_AUTH_TOKEN = "auth_token"
        private const val KEY_PENDING_EMAIL = "pending_email"
        private const val KEY_PENDING_PASSWORD = "pending_password"
        private const val KEY_PENDING_STATUS = "pending_status"
    }
}
