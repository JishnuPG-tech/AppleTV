package com.appletv.clone.ui

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.appletv.clone.data.ApiConfig
import com.appletv.clone.data.CatalogRepository
import com.appletv.clone.data.Episode
import com.appletv.clone.data.MediaItem
import com.appletv.clone.data.SampleCatalog
import com.appletv.clone.data.TvTab
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AppleTvUiState(
    val selectedTab: TvTab = TvTab.HOME,
    val darkTheme: Boolean = true,
    val heroIndex: Int = 0,
    val selectedGenre: String = "All",
    val searchQuery: String = "",
    val watchlistIds: Set<String> = setOf("severance", "silo"),
    val catalog: List<MediaItem> = emptyList(),
    val isInitialLoading: Boolean = true,
    val detailItem: MediaItem? = null,
    val playerItem: MediaItem? = null,
    val playerEpisode: Episode? = null,
    val isPlaying: Boolean = true,
    val playerProgress: Float = 0.28f,
    val showProfileSheet: Boolean = false,
    val serverUrl: String = ApiConfig.DEFAULT_BASE_URL,
    val apiKey: String = "",
    val isSyncing: Boolean = false,
    val isServerLive: Boolean = false,
    val syncStatus: String = "Demo catalog loaded",
    val onboardingComplete: Boolean = false,
    val userEmail: String = "",
    val profileName: String = "Jishnu PG",
    val profilePhotoUri: String = "",
    val authToken: String = "",
    val authLoading: Boolean = false,
    val authError: String? = null,
    val upcomingItems: List<com.appletv.clone.data.UpcomingEntry> = emptyList(),
    val upcomingLoading: Boolean = false,
    val remindedUpcomingIds: Set<String> = emptySet(),
    val downloadBannerMessage: String? = null,
)

class AppleTvViewModel(application: Application) : AndroidViewModel(application) {
    private val apiConfig = ApiConfig(application)
    private val repository = CatalogRepository(apiConfig)

    private val _uiState = MutableStateFlow(
        AppleTvUiState(
            serverUrl = apiConfig.baseUrl,
            apiKey = apiConfig.apiKey,
            onboardingComplete = apiConfig.onboardingComplete || apiConfig.authToken.isNotBlank(),
            userEmail = apiConfig.userEmail,
            profileName = apiConfig.profileName,
            profilePhotoUri = apiConfig.profilePhotoUri,
            authToken = apiConfig.authToken,
            remindedUpcomingIds = com.appletv.clone.data.UpcomingReminderStore.loadAll(application),
        )
    )
    val uiState: StateFlow<AppleTvUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            refreshUpcoming()
        }
        viewModelScope.launch {
            while (true) {
                syncFromServer()
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    fun completeOnboarding(email: String, name: String) {
        apiConfig.userEmail = email
        apiConfig.profileName = name.ifBlank { "Jishnu PG" }
        apiConfig.onboardingComplete = true
        _uiState.update {
            it.copy(
                onboardingComplete = true,
                userEmail = apiConfig.userEmail,
                profileName = apiConfig.profileName,
            )
        }
    }

    fun selectTab(tab: TvTab) = _uiState.update { it.copy(selectedTab = tab) }
    fun toggleTheme() = _uiState.update { it.copy(darkTheme = !it.darkTheme) }
    fun selectHero(index: Int) = _uiState.update { it.copy(heroIndex = index % it.catalog.size.coerceAtLeast(1)) }
    fun selectGenre(genre: String) = _uiState.update { it.copy(selectedGenre = genre) }
    fun updateSearch(query: String) = _uiState.update { it.copy(searchQuery = query) }

    fun toggleWatchlist(id: String) = _uiState.update { state ->
        val next = state.watchlistIds.toMutableSet()
        if (!next.add(id)) next.remove(id)
        apiConfig.watchlistIds = next
        state.copy(watchlistIds = next)
    }

    fun openDetail(item: MediaItem) = _uiState.update { it.copy(detailItem = item) }
    fun closeDetail() = _uiState.update { it.copy(detailItem = null) }

    fun openPlayer(item: MediaItem, episode: Episode = item.episodes.first()) = _uiState.update {
        it.copy(detailItem = null, playerItem = item, playerEpisode = episode, isPlaying = true)
    }

    fun closePlayer() = _uiState.update { it.copy(playerItem = null, playerEpisode = null) }
    fun togglePlayPause() = _uiState.update { it.copy(isPlaying = !it.isPlaying) }
    fun seekTo(progress: Float) = _uiState.update { it.copy(playerProgress = progress.coerceIn(0f, 1f)) }

    fun openProfile() = _uiState.update { it.copy(showProfileSheet = true) }
    fun closeProfile() = _uiState.update { it.copy(showProfileSheet = false) }

    fun updateProfilePhoto(uri: String) {
        apiConfig.profilePhotoUri = uri
        _uiState.update { it.copy(profilePhotoUri = apiConfig.profilePhotoUri) }
    }

    fun updateProfileName(name: String) {
        apiConfig.profileName = name.ifBlank { "Jishnu PG" }
        _uiState.update { it.copy(profileName = apiConfig.profileName) }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun signIn(email: String, password: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(authLoading = true, authError = null) }
            val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val conn = (java.net.URL(apiConfig.loginUrl()).openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        doOutput = true
                        connectTimeout = 15_000
                        readTimeout = 15_000
                        setRequestProperty("Content-Type", "application/json")
                    }
                    val body = org.json.JSONObject()
                        .put("email", email.trim())
                        .put("password", password)
                        .toString()
                    conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val raw = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val json = runCatching { org.json.JSONObject(raw) }.getOrNull()
                    if (code in 200..299 && json?.optBoolean("ok", false) == true) {
                        val avatarUrl = json.optString("profile_image_url", "")
                            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
                            .orEmpty()
                        apiConfig.profilePhotoUri = avatarUrl
                        Triple(
                            true,
                            json.optString("token", ""),
                            json.optString("display_name", "Jishnu P G"),
                        )
                    } else {
                        Triple(
                            false,
                            "",
                            json?.optString("error", "Invalid email or password") ?: "Invalid email or password",
                        )
                    }
                }.getOrElse { Triple(false, "", "Network error. Please try again.") }
            }
            if (result.first && result.second.isNotBlank()) {
                apiConfig.userEmail = email.trim()
                apiConfig.authToken = result.second
                apiConfig.profileName = result.third.ifBlank { "Jishnu P G" }
                _uiState.update {
                    it.copy(
                        authLoading = false,
                        authError = null,
                        userEmail = apiConfig.userEmail,
                        authToken = apiConfig.authToken,
                        profileName = apiConfig.profileName,
                        profilePhotoUri = apiConfig.profilePhotoUri,
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        authLoading = false,
                        authError = result.third,
                    )
                }
            }
        }
    }

    fun refreshUpcoming() {
        viewModelScope.launch {
            _uiState.update { it.copy(upcomingLoading = true) }
            val items = repository.fetchUpcoming("IN")
            _uiState.update {
                it.copy(
                    upcomingItems = if (items.isNotEmpty()) items else it.upcomingItems,
                    upcomingLoading = false,
                )
            }
        }
    }

    fun toggleUpcomingReminder(context: Context, id: String, title: String = "", releaseDate: String = "") {
        val next = com.appletv.clone.data.UpcomingReminderStore.toggle(context, id, title, releaseDate)
        _uiState.update { it.copy(remindedUpcomingIds = next) }
    }

    fun signOut() {
        apiConfig.authToken = ""
        apiConfig.onboardingComplete = false
        _uiState.update {
            it.copy(
                authToken = "",
                onboardingComplete = false,
                authError = null,
                showProfileSheet = false,
            )
        }
    }

    fun saveServerConfigAndSync(url: String, key: String) {
        apiConfig.baseUrl = url
        apiConfig.apiKey = key
        _uiState.update { it.copy(serverUrl = apiConfig.baseUrl, apiKey = apiConfig.apiKey) }
        syncFromServer()
    }

    fun syncFromServer() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, syncStatus = "Connecting to server…") }
            val result = repository.fetchCatalog()
            _uiState.update {
                it.copy(
                    catalog = result.items,
                    heroIndex = 0,
                    isSyncing = false,
                    isInitialLoading = false,
                    isServerLive = result.isLive,
                    syncStatus = result.statusMessage,
                )
            }
        }
    }

    fun showDownloadBanner(message: String) {
        _uiState.update { it.copy(downloadBannerMessage = message, syncStatus = message) }
        viewModelScope.launch {
            kotlinx.coroutines.delay(2_800)
            _uiState.update { if (it.downloadBannerMessage == message) it.copy(downloadBannerMessage = null) else it }
        }
    }

    fun enqueueDownload(
        context: Context,
        item: MediaItem,
        episode: Episode = item.episodes.first(),
        downloadKey: String = item.id,
        displayTitle: String = item.title,
    ) {
        val url = episode.streamUrl ?: item.streamUrl ?: return
        val message = com.appletv.clone.data.ParallelDownloader.startOrToggle(context, downloadKey, displayTitle, url)
        if (message != null) {
            android.widget.Toast.makeText(context.applicationContext, message, android.widget.Toast.LENGTH_SHORT).show()
            showDownloadBanner(message)
        }
    }
}
