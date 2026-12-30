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
import com.appletv.clone.data.ParallelDownloader
import com.appletv.clone.data.ProgressSync
import com.appletv.clone.data.WatchProgressStore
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
    val watchlistIds: Set<String> = emptySet(),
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
    val profileName: String = "Account",
    val profilePhotoUri: String = "",
    val authToken: String = "",
    val authLoading: Boolean = false,
    val authError: String? = null,
    val pendingEmail: String = "",
    val pendingPassword: String = "",
    val pendingStatus: String = "",
    val upcomingItems: List<com.appletv.clone.data.UpcomingEntry> = emptyList(),
    val upcomingLoading: Boolean = false,
    val remindedUpcomingIds: Set<String> = emptySet(),
    val downloadBannerMessage: String? = null,
)

class AppleTvViewModel(application: Application) : AndroidViewModel(application) {
    private val apiConfig = ApiConfig(application)
    private val repository = CatalogRepository(
        apiConfig,
        java.io.File(application.filesDir, "catalog_cache.json"),
    )

    private val _uiState = MutableStateFlow(
        AppleTvUiState(
            serverUrl = apiConfig.baseUrl,
            apiKey = apiConfig.apiKey,
            onboardingComplete = apiConfig.onboardingComplete || apiConfig.authToken.isNotBlank(),
            userEmail = apiConfig.userEmail,
            profileName = apiConfig.profileName,
            profilePhotoUri = apiConfig.profilePhotoUri,
            authToken = apiConfig.authToken,
            pendingEmail = apiConfig.pendingEmail,
            pendingPassword = apiConfig.pendingPassword,
            pendingStatus = apiConfig.pendingStatus,
            watchlistIds = apiConfig.watchlistIds,
            remindedUpcomingIds = com.appletv.clone.data.UpcomingReminderStore.loadAll(application),
        )
    )
    val uiState: StateFlow<AppleTvUiState> = _uiState.asStateFlow()

    init {
        com.appletv.clone.data.ParallelDownloader.restore(application)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val cached = repository.loadCachedCatalog()
            if (cached.isNotEmpty()) {
                _uiState.update { state ->
                    if (state.catalog.isEmpty()) {
                        state.copy(
                            catalog = cached,
                            isInitialLoading = false,
                            syncStatus = "Loaded ${cached.size} cached titles (offline)",
                        )
                    } else {
                        state
                    }
                }
            }
        }
        if (apiConfig.authToken.isNotBlank()) {
            ProgressSync.pull(application)
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                com.appletv.clone.nativebridge.LocalStreamEngine.provisionAndStart(
                    apiConfig.baseUrl,
                    apiConfig.authToken,
                )
            }
        }
        viewModelScope.launch {
            refreshUpcoming()
        }
        viewModelScope.launch {
            while (true) {
                syncFromServer()
                kotlinx.coroutines.delay(5 * 60_000)
            }
        }
    }

    fun completeOnboarding(email: String, name: String) {
        apiConfig.userEmail = email
        apiConfig.profileName = name.ifBlank { "Account" }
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

    /** Plays the downloaded copy when there is one, so it works offline from every screen. */
    fun openPlayer(
        item: MediaItem,
        episode: Episode? = if (item.isSeries) WatchProgressStore.nextEpisode(item) else item.episodes.firstOrNull(),
        localUri: String? = null,
    ) {
        val downloadKey = if (item.isSeries && episode != null) "${item.id}_s${episode.season}_e${episode.number}" else item.id
        val local = localUri
            ?: ParallelDownloader.localFileUri(getApplication(), downloadKey)
            // The series header button saves the first episode under the show's own id.
            ?: item.id.takeIf { item.isSeries && episode != null && episode == item.episodes.firstOrNull() }
                ?.let { ParallelDownloader.localFileUri(getApplication(), it) }
        var media = item
        var chosen = episode
        if (local != null) {
            val offline = (episode ?: Episode(1, item.title, "Offline")).copy(streamUrl = local, variants = emptyList())
            media = item.copy(
                streamUrl = local,
                variants = emptyList(),
                episodes = item.episodes.map {
                    if (it.season == offline.season && it.number == offline.number) offline else it
                }.ifEmpty { listOf(offline) },
            )
            chosen = offline
        }
        if ((chosen?.streamUrl ?: media.streamUrl).isNullOrBlank()) return
        _uiState.update { it.copy(playerItem = media, playerEpisode = chosen, isPlaying = true) }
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
        apiConfig.profileName = name.ifBlank { "Account" }
        _uiState.update { it.copy(profileName = apiConfig.profileName) }
    }

    fun clearAuthError() {
        _uiState.update { it.copy(authError = null) }
    }

    fun register(
        name: String,
        email: String,
        password: String,
        photoUri: String,
        onResult: (Boolean, String?) -> Unit,
    ) {
        viewModelScope.launch {
            val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                var conn: java.net.HttpURLConnection? = null
                try {
                    val fcmToken = runCatching {
                        com.google.android.gms.tasks.Tasks.await(
                            com.google.firebase.messaging.FirebaseMessaging.getInstance().token,
                            5,
                            java.util.concurrent.TimeUnit.SECONDS,
                        )
                    }.getOrDefault("").orEmpty()
                    val url = java.net.URL(apiConfig.registerUrl())
                    conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15_000
                        readTimeout = 20_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json")
                    }
                    val payload = org.json.JSONObject()
                        .put("name", name.trim())
                        .put("email", email.trim())
                        .put("password", password)
                        .apply { if (fcmToken.isNotBlank()) put("fcm_token", fcmToken) }
                        .toString()
                    conn.outputStream.use { it.write(payload.toByteArray()) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                    val obj = if (body.isNotBlank()) org.json.JSONObject(body) else org.json.JSONObject()
                    if (code in 200..299 && obj.optBoolean("ok", false)) {
                        if (code == 202 || obj.optBoolean("pending", false)) {
                            Triple(true, "PENDING", obj.optString("message", "Request sent! Waiting for admin approval."))
                        } else {
                            Triple(true, obj.optString("token"), obj.optString("display_name", name.trim()))
                        }
                    } else {
                        Triple(false, null, obj.optString("error", "Registration failed"))
                    }
                } catch (e: Throwable) {
                    Triple(false, null, e.message ?: "Network error")
                } finally {
                    conn?.disconnect()
                }
            }
            if (res.first && res.second == "PENDING") {
                val cleanEmail = email.trim()
                apiConfig.pendingEmail = cleanEmail
                apiConfig.pendingPassword = password
                apiConfig.pendingStatus = "pending"
                if (photoUri.isNotBlank()) apiConfig.profilePhotoUri = photoUri
                com.appletv.clone.data.ApprovalCheckJobService.schedule(getApplication())
                _uiState.update {
                    it.copy(
                        pendingEmail = cleanEmail,
                        pendingPassword = password,
                        pendingStatus = "pending",
                        profilePhotoUri = if (photoUri.isNotBlank()) photoUri else it.profilePhotoUri,
                    )
                }
                onResult(true, res.third)
                return@launch
            }
            if (res.first && !res.second.isNullOrBlank()) {
                val cleanName = res.third.ifBlank { name.trim() }
                apiConfig.userEmail = email.trim()
                apiConfig.profileName = cleanName
                apiConfig.authToken = res.second!!
                if (photoUri.isNotBlank()) apiConfig.profilePhotoUri = photoUri
                apiConfig.onboardingComplete = true
                _uiState.update {
                    it.copy(
                        userEmail = email.trim(),
                        profileName = cleanName,
                        profilePhotoUri = if (photoUri.isNotBlank()) photoUri else it.profilePhotoUri,
                        authToken = res.second!!,
                        onboardingComplete = true,
                    )
                }
                onResult(true, null)
            } else {
                onResult(false, res.third)
            }
        }
    }

    /** Asks the server whether a pending account is approved yet. Reports "approved", "pending" or "rejected". */
    fun checkApproval(email: String, password: String, onResult: (String) -> Unit) {
        viewModelScope.launch {
            val status = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    com.appletv.clone.data.ApprovalCheckJobService.queryApprovalStatus(
                        apiConfig.loginUrl(),
                        email,
                        password,
                    )
                }.getOrDefault("pending")
            }
            when (status) {
                "approved" -> {
                    apiConfig.pendingStatus = "approved"
                    com.appletv.clone.data.ApprovalCheckJobService.cancel(getApplication())
                    com.appletv.clone.data.ApprovalCheckJobService.showNotification(
                        getApplication(),
                        title = "Registration Approved",
                        body = "Your Vuro account ($email) is approved. Tap to sign in.",
                    )
                    signIn(email, password) {
                        apiConfig.clearPendingApproval()
                        _uiState.update { it.copy(pendingEmail = "", pendingPassword = "", pendingStatus = "") }
                        onResult("approved")
                    }
                }
                "rejected" -> {
                    apiConfig.pendingStatus = "rejected"
                    com.appletv.clone.data.ApprovalCheckJobService.cancel(getApplication())
                    com.appletv.clone.data.ApprovalCheckJobService.showNotification(
                        getApplication(),
                        title = "Registration Declined",
                        body = "The admin declined your registration request for $email.",
                    )
                    _uiState.update { it.copy(pendingStatus = "rejected") }
                    onResult("rejected")
                }
                else -> onResult("pending")
            }
        }
    }

    fun cancelPendingApproval() {
        com.appletv.clone.data.ApprovalCheckJobService.cancel(getApplication())
        apiConfig.clearPendingApproval()
        _uiState.update { it.copy(pendingEmail = "", pendingPassword = "", pendingStatus = "") }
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
                            json.optString("display_name", ""),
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
                val cleanEmail = email.trim()
                apiConfig.userEmail = cleanEmail
                apiConfig.authToken = result.second
                apiConfig.profileName = result.third.ifBlank { cleanEmail.substringBefore("@").ifBlank { "Account" } }
                apiConfig.clearPendingApproval()
                com.appletv.clone.data.ApprovalCheckJobService.cancel(getApplication())
                _uiState.update {
                    it.copy(
                        authLoading = false,
                        authError = null,
                        userEmail = apiConfig.userEmail,
                        authToken = apiConfig.authToken,
                        profileName = apiConfig.profileName,
                        profilePhotoUri = apiConfig.profilePhotoUri,
                        pendingEmail = "",
                        pendingPassword = "",
                        pendingStatus = "",
                    )
                }
                syncFromServer()
                viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    com.appletv.clone.nativebridge.LocalStreamEngine.provisionAndStart(
                        apiConfig.baseUrl,
                        apiConfig.authToken,
                    )
                }
                ProgressSync.pull(getApplication())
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
        com.appletv.clone.nativebridge.LocalStreamEngine.stop()
        apiConfig.authToken = ""
        apiConfig.onboardingComplete = false
        _uiState.update {
            it.copy(
                authToken = "",
                onboardingComplete = false,
                authError = null,
                showProfileSheet = false,
                playerItem = null,
                playerEpisode = null,
                detailItem = null,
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
            if (result.isUnauthorized) {
                signOut()
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        isInitialLoading = false,
                        isServerLive = false,
                        authError = null,
                        syncStatus = result.statusMessage,
                    )
                }
                return@launch
            }
            _uiState.update {
                it.copy(
                    catalog = if (result.isLive) result.items else it.catalog,
                    heroIndex = it.heroIndex.coerceIn(0, (result.items.size - 1).coerceAtLeast(0)),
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
        episode: Episode? = item.episodes.firstOrNull(),
        downloadKey: String = item.id,
        displayTitle: String = item.title,
    ) {
        val url = episode?.streamUrl ?: item.streamUrl ?: return
        val message = com.appletv.clone.data.ParallelDownloader.startOrToggle(context, downloadKey, displayTitle, url)
        if (message != null) {
            android.widget.Toast.makeText(context.applicationContext, message, android.widget.Toast.LENGTH_SHORT).show()
            showDownloadBanner(message)
        }
    }
}
