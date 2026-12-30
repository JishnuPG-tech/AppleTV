package com.appletv.clone.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.compose.AsyncImage
import com.appletv.clone.data.ApiConfig
import com.appletv.clone.data.ParallelDownloader
import com.appletv.clone.data.SettingsStore
import com.appletv.clone.ui.components.applePressScale
import dev.liquiddroid.compose.LiquidSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class SettingsPage {
    Root,
    Profile,
    Language,
    Speed,
    Quality,
    Location,
    Privacy,
    Licenses,
    About,
}

private val AccentBlue = Color(0xFF0A84FF)
private val DangerRed = Color(0xFFFF453A)
private val SecondaryLabel = Color(0x99EBEBF5)
private val Hairline = Color(0x1FEBEBF5)
private val SurfaceCard = Color(0xFF1C1C1E)
private val SurfaceElevated = Color(0xFF2C2C2E)

/**
 * Apple TV Settings screen with full-screen animated sub-pages, inset hairlines,
 * short scannable copy, and live wiring to SettingsStore and ApiConfig.
 */
@Composable
internal fun SettingsScreen(
    name: String,
    email: String,
    photo: String,
    onName: (String) -> Unit,
    onPhoto: (String) -> Unit,
    onClose: () -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    val config = remember(context) { ApiConfig(context) }
    val scope = rememberCoroutineScope()

    var currentPage by remember { mutableStateOf(SettingsPage.Root) }
    var showClearCacheDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    // Persisted device settings
    var speed by remember { mutableFloatStateOf(SettingsStore.speed(context)) }
    var audioLang by remember { mutableStateOf(SettingsStore.audioLanguage(context)) }
    var quality by remember { mutableStateOf(SettingsStore.quality(context)) }
    var wifiOnly by remember { mutableStateOf(SettingsStore.wifiOnly(context)) }
    var location by remember { mutableStateOf(SettingsStore.location(context)) }
    var customFolderUri by remember { mutableStateOf(SettingsStore.customFolderUri(context)) }
    var customFolderLabel by remember { mutableStateOf(SettingsStore.customFolderLabel(context)) }

    // Persisted notification toggles
    var notifReleases by remember { mutableStateOf(config.notifNewReleases) }
    var notifReminders by remember { mutableStateOf(config.notifReminders) }
    var notifDownloads by remember { mutableStateOf(config.notifDownloads) }

    // Live cache size
    var cacheBytes by remember { mutableLongStateOf(0L) }
    LaunchedEffect(currentPage) {
        if (currentPage == SettingsPage.Root) {
            cacheBytes = withContext(Dispatchers.IO) {
                runCatching {
                    val loader = Coil.imageLoader(context)
                    @OptIn(ExperimentalCoilApi::class)
                    (loader.diskCache?.size ?: 0L) + (loader.memoryCache?.size?.toLong() ?: 0L)
                }.getOrDefault(0L)
            }
        }
    }

    val locations = remember(context) { ParallelDownloader.locations(context) }
    val locationLabel = remember(customFolderUri, customFolderLabel, location, locations) {
        if (customFolderUri.isNotBlank()) {
            customFolderLabel.ifBlank { ParallelDownloader.formatFolderLabel(customFolderUri) }
        } else {
            val raw = locations.firstOrNull { it.first == location }?.second ?: "Downloads"
            raw.removeSuffix(" folder").ifBlank { "Downloads" }
        }
    }
    val audioLangLabel = remember(audioLang) {
        when (audioLang.lowercase()) {
            "en" -> "English"
            "ml" -> "Malayalam"
            "ta" -> "Tamil"
            "hi" -> "Hindi"
            else -> "Auto"
        }
    }
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "3.2.0"
        }.getOrDefault("3.2.0")
    }
    val cacheLabel = remember(cacheBytes) {
        val mb = cacheBytes / (1024.0 * 1024.0)
        if (mb < 0.1) "Empty" else "%.1f MB".format(mb)
    }

    BackHandler {
        if (currentPage != SettingsPage.Root) {
            currentPage = SettingsPage.Root
        } else {
            onClose()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        AnimatedContent(
            targetState = currentPage,
            transitionSpec = {
                val forward = targetState != SettingsPage.Root
                if (forward) {
                    (slideInHorizontally(tween(240)) { it / 3 } + fadeIn(tween(200)))
                        .togetherWith(slideOutHorizontally(tween(240)) { -it / 6 } + fadeOut(tween(160)))
                } else {
                    (slideInHorizontally(tween(240)) { -it / 6 } + fadeIn(tween(200)))
                        .togetherWith(slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(160)))
                }
            },
            label = "settings_navigation",
        ) { page ->
            when (page) {
                SettingsPage.Root -> RootSettingsContent(
                    name = name,
                    email = email,
                    photo = photo,
                    audioLangLabel = audioLangLabel,
                    speedLabel = formatSpeed(speed),
                    quality = quality,
                    locationLabel = locationLabel,
                    wifiOnly = wifiOnly,
                    notifReleases = notifReleases,
                    notifReminders = notifReminders,
                    notifDownloads = notifDownloads,
                    cacheLabel = cacheLabel,
                    appVersion = appVersion,
                    onBack = onClose,
                    onOpenPage = { currentPage = it },
                    onWifiOnlyChange = {
                        wifiOnly = it
                        SettingsStore.setWifiOnly(context, it)
                    },
                    onNotifReleasesChange = {
                        notifReleases = it
                        config.notifNewReleases = it
                    },
                    onNotifRemindersChange = {
                        notifReminders = it
                        config.notifReminders = it
                    },
                    onNotifDownloadsChange = {
                        notifDownloads = it
                        config.notifDownloads = it
                    },
                    onClearCache = { showClearCacheDialog = true },
                    onSignOut = { showSignOutDialog = true },
                )

                SettingsPage.Profile -> ProfileSubPage(
                    name = name,
                    email = email,
                    photo = photo,
                    onName = onName,
                    onPhoto = onPhoto,
                    onBack = { currentPage = SettingsPage.Root },
                )

                SettingsPage.Language -> OptionListSubPage(
                    title = "Audio Language",
                    footer = "Preferred track when multiple audio streams exist.",
                    options = listOf(
                        SelectionOption("", "Auto", "Use stream default"),
                        SelectionOption("en", "English"),
                        SelectionOption("ml", "Malayalam"),
                        SelectionOption("ta", "Tamil"),
                        SelectionOption("hi", "Hindi"),
                    ),
                    selectedKey = audioLang,
                    onSelect = {
                        audioLang = it
                        SettingsStore.setAudioLanguage(context, it)
                        currentPage = SettingsPage.Root
                    },
                    onBack = { currentPage = SettingsPage.Root },
                )

                SettingsPage.Speed -> OptionListSubPage(
                    title = "Playback Speed",
                    footer = "Default speed applied when opening the player.",
                    options = listOf(
                        SelectionOption("1.0", "1.0×", "Normal"),
                        SelectionOption("1.25", "1.25×"),
                        SelectionOption("1.5", "1.5×"),
                        SelectionOption("2.0", "2.0×"),
                    ),
                    selectedKey = speed.toString(),
                    onSelect = { key ->
                        val v = key.toFloatOrNull() ?: 1f
                        speed = v
                        SettingsStore.setSpeed(context, v)
                        currentPage = SettingsPage.Root
                    },
                    onBack = { currentPage = SettingsPage.Root },
                )

                SettingsPage.Quality -> OptionListSubPage(
                    title = "Download Quality",
                    footer = "Used as the default when downloading titles.",
                    options = listOf(
                        SelectionOption("4K", "4K Ultra HD", "Largest files"),
                        SelectionOption("1080p", "1080p Full HD", "Recommended"),
                        SelectionOption("720p", "720p HD", "Compact size"),
                    ),
                    selectedKey = quality,
                    onSelect = {
                        quality = it
                        SettingsStore.setQuality(context, it)
                        currentPage = SettingsPage.Root
                    },
                    onBack = { currentPage = SettingsPage.Root },
                )

                SettingsPage.Location -> StorageLocationSubPage(
                    activeLabel = locationLabel,
                    activeDir = ParallelDownloader.getDownloadDir(context),
                    hasCustomFolder = customFolderUri.isNotBlank(),
                    onFolderPicked = { uri ->
                        runCatching {
                            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                            context.contentResolver.takePersistableUriPermission(uri, flags)
                        }
                        val uriStr = uri.toString()
                        val label = ParallelDownloader.formatFolderLabel(uriStr)
                        customFolderUri = uriStr
                        customFolderLabel = label
                        SettingsStore.setCustomFolderUri(context, uriStr)
                        SettingsStore.setCustomFolderLabel(context, label)
                    },
                    onResetDefault = {
                        customFolderUri = ""
                        customFolderLabel = ""
                        location = "downloads"
                        SettingsStore.setCustomFolderUri(context, "")
                        SettingsStore.setCustomFolderLabel(context, "")
                        SettingsStore.setLocation(context, "downloads")
                    },
                    onBack = { currentPage = SettingsPage.Root },
                )

                SettingsPage.Privacy -> InfoSubPage(
                    title = "Privacy",
                    onBack = { currentPage = SettingsPage.Root },
                    sections = listOf(
                        "On-Device Data" to "Profile name, avatar, watchlist, and downloads stay on this device inside your Download/FlashFile folder.",
                        "Synced Data" to "Vuro authentication and per-user watch progress sync securely over HTTPS with your private streaming server.",
                        "Crash Reports" to "If the app crashes, a sanitized stack trace (with login tokens removed) is sent to the server admin on the next launch to help fix bugs.",
                        "Credentials" to "Auth tokens are stored with Android EncryptedSharedPreferences (fail-closed).",
                        "No Tracking" to "No third-party analytics, ads, or data sharing.",
                    ),
                )

                SettingsPage.Licenses -> InfoSubPage(
                    title = "Licenses",
                    onBack = { currentPage = SettingsPage.Root },
                    sections = listOf(
                        "Vuro License" to "MIT License — Copyright (c) 2026 Jishnu P G.\nPermission is hereby granted, free of charge, to use, copy, modify, and distribute this software subject to including the copyright notice.",
                        "TMDB & JustWatch" to "Uses the TMDB API for metadata. Not endorsed or certified by TMDB. Provider logos by JustWatch.",
                        "Open Source" to "Kotlin · Jetpack Compose · Media3 ExoPlayer · LibVLC · Coil · LiquidDroid · Rust Axum · Tokio · Grammers MTProto · Argon2",
                    ),
                )

                SettingsPage.About -> InfoSubPage(
                    title = "About Vuro",
                    onBack = { currentPage = SettingsPage.Root },
                    sections = listOf(
                        "App" to "Vuro v$appVersion",
                        "Description" to "Private native Kotlin + Jetpack Compose streaming app powered by a custom Rust MTProto backend (tg-stream), PostgreSQL, and TMDB metadata.",
                        "Engine" to "Embedded Rust MTProto (libapex_stream.so) with Render sidecar fallback for >2 GB files.",
                        "Downloads" to "4-segment crash-safe downloader (DownloadManifest + SegmentedTransfer) with queue, auto-resume, and real container extensions.",
                        "Player" to "Media3 ExoPlayer & LibVLC Native with automatic decoder fallback.",
                        "License" to "MIT License · Jishnu P G",
                    ),
                )
            }
        }
    }

    if (showClearCacheDialog) {
        AlertDialog(
            onDismissRequest = { showClearCacheDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Clear Cache?", color = Color.White, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Removes cached poster artwork ($cacheLabel). Images will reload as needed.",
                    color = SecondaryLabel,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearCacheDialog = false
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                runCatching {
                                    val loader = Coil.imageLoader(context)
                                    loader.memoryCache?.clear()
                                    @OptIn(ExperimentalCoilApi::class)
                                    loader.diskCache?.clear()
                                }
                            }
                            cacheBytes = 0L
                        }
                    },
                ) {
                    Text("Clear", color = AccentBlue, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearCacheDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = SurfaceCard,
            title = { Text("Sign Out?", color = Color.White, fontWeight = FontWeight.SemiBold) },
            text = {
                Text(
                    "Local watch progress and downloads remain on this device.",
                    color = SecondaryLabel,
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                ) {
                    Text("Sign Out", color = DangerRed, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel", color = Color.White)
                }
            },
        )
    }
}

@Composable
private fun RootSettingsContent(
    name: String,
    email: String,
    photo: String,
    audioLangLabel: String,
    speedLabel: String,
    quality: String,
    locationLabel: String,
    wifiOnly: Boolean,
    notifReleases: Boolean,
    notifReminders: Boolean,
    notifDownloads: Boolean,
    cacheLabel: String,
    appVersion: String,
    onBack: () -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    onWifiOnlyChange: (Boolean) -> Unit,
    onNotifReleasesChange: (Boolean) -> Unit,
    onNotifRemindersChange: (Boolean) -> Unit,
    onNotifDownloadsChange: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onSignOut: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header") {
            SettingsTopBar(title = "Settings", onBack = onBack)
        }

        // Account Card
        item(key = "account_card") {
            AccountHeaderCard(
                name = name,
                email = email,
                photo = photo,
                onClick = { onOpenPage(SettingsPage.Profile) },
            )
        }

        // Playback
        item(key = "playback") {
            SettingsSection(title = "PLAYBACK") {
                SettingsRow(
                    icon = Icons.Outlined.Language,
                    title = "Audio Language",
                    value = audioLangLabel,
                    onClick = { onOpenPage(SettingsPage.Language) },
                )
                InsetDivider()
                SettingsRow(
                    icon = Icons.Outlined.Speed,
                    title = "Default Speed",
                    value = speedLabel,
                    onClick = { onOpenPage(SettingsPage.Speed) },
                )
            }
        }

        // Downloads
        item(key = "downloads") {
            SettingsSection(title = "DOWNLOADS") {
                SettingsRow(
                    icon = Icons.Outlined.HighQuality,
                    title = "Quality",
                    value = quality,
                    onClick = { onOpenPage(SettingsPage.Quality) },
                )
                InsetDivider()
                SettingsRow(
                    icon = Icons.Outlined.Folder,
                    title = "Save Location",
                    value = locationLabel,
                    onClick = { onOpenPage(SettingsPage.Location) },
                )
                InsetDivider()
                SettingsToggleRow(
                    icon = Icons.Outlined.Wifi,
                    title = "Wi-Fi Only",
                    checked = wifiOnly,
                    onCheckedChange = onWifiOnlyChange,
                )
            }
        }

        // Notifications
        item(key = "notifications") {
            SettingsSection(title = "NOTIFICATIONS") {
                SettingsToggleRow(
                    icon = Icons.Outlined.Notifications,
                    title = "New Releases",
                    checked = notifReleases,
                    onCheckedChange = onNotifReleasesChange,
                )
                InsetDivider()
                SettingsToggleRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Reminders",
                    checked = notifReminders,
                    onCheckedChange = onNotifRemindersChange,
                )
                InsetDivider()
                SettingsToggleRow(
                    icon = Icons.Outlined.Download,
                    title = "Downloads",
                    checked = notifDownloads,
                    onCheckedChange = onNotifDownloadsChange,
                )
            }
        }

        // General
        item(key = "general") {
            SettingsSection(title = "GENERAL") {
                SettingsRow(
                    icon = Icons.Outlined.CleaningServices,
                    title = "Clear Cache",
                    value = cacheLabel,
                    onClick = onClearCache,
                )
                InsetDivider()
                SettingsRow(
                    icon = Icons.Outlined.Shield,
                    title = "Privacy",
                    onClick = { onOpenPage(SettingsPage.Privacy) },
                )
                InsetDivider()
                SettingsRow(
                    icon = Icons.Outlined.Code,
                    title = "Licenses",
                    onClick = { onOpenPage(SettingsPage.Licenses) },
                )
                InsetDivider()
                SettingsRow(
                    icon = Icons.Outlined.Info,
                    title = "About",
                    value = "v$appVersion",
                    onClick = { onOpenPage(SettingsPage.About) },
                )
            }
        }

        // Sign Out
        item(key = "sign_out") {
            SettingsCard {
                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.Logout,
                    title = "Sign Out",
                    titleColor = DangerRed,
                    iconTint = DangerRed,
                    iconBg = DangerRed.copy(alpha = 0.14f),
                    showChevron = false,
                    onClick = onSignOut,
                )
            }
        }
    }
}

@Composable
private fun AccountHeaderCard(
    name: String,
    email: String,
    photo: String,
    onClick: () -> Unit,
) {
    val displayName = name.ifBlank { "Vuro User" }
    val displayEmail = email.ifBlank { "Tap to edit profile" }
    val initials = remember(displayName) {
        displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "TV" }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6)))),
            contentAlignment = Alignment.Center,
        ) {
            if (photo.isNotBlank()) {
                AsyncImage(
                    model = photo,
                    contentDescription = "Profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    text = initials,
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = displayEmail,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                color = SecondaryLabel,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = SecondaryLabel,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ProfileSubPage(
    name: String,
    email: String,
    photo: String,
    onName: (String) -> Unit,
    onPhoto: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var draftName by remember(name) { mutableStateOf(name) }

    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                val dest = File(context.filesDir, "profile_avatar_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                context.filesDir.listFiles { f -> f.name.startsWith("profile_avatar_") && f != dest }
                    ?.forEach { it.delete() }
                onPhoto(Uri.fromFile(dest).toString())
            }
        }
    }

    val initials = remember(draftName) {
        draftName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2)
            .joinToString("") { it.first().uppercase() }.ifBlank { "TV" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header") {
            SettingsTopBar(title = "Profile", onBack = onBack)
        }

        item(key = "avatar") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(96.dp)
                        .clickable { photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6))))
                            .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (photo.isNotBlank()) {
                            AsyncImage(
                                model = photo,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text(
                                text = initials,
                                color = Color.White,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(AccentBlue)
                            .border(2.dp, Color.Black, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Change photo",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                if (photo.isNotBlank()) {
                    Text(
                        text = "Remove Photo",
                        color = DangerRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onPhoto("") }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        item(key = "fields") {
            SettingsSection(title = "ACCOUNT DETAILS") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "DISPLAY NAME",
                        color = SecondaryLabel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                    )
                    androidx.compose.foundation.text.BasicTextField(
                        value = draftName,
                        onValueChange = {
                            draftName = it.take(40)
                            val trimmed = it.trim()
                            if (trimmed.isNotEmpty()) onName(trimmed)
                        },
                        singleLine = true,
                        textStyle = androidx.compose.ui.text.TextStyle(
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(AccentBlue),
                        decorationBox = { innerTextField ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(SurfaceElevated)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (draftName.isEmpty()) {
                                        Text(
                                            text = "Enter your name",
                                            color = SecondaryLabel,
                                            fontSize = 16.sp,
                                        )
                                    }
                                    innerTextField()
                                }
                            }
                        },
                    )
                }
                InsetDivider(startPadding = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "EMAIL",
                            color = SecondaryLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp,
                        )
                        Text(
                            text = email.ifBlank { "Not signed in" },
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (email.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AccentBlue.copy(alpha = 0.16f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = "Active",
                                color = AccentBlue,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class SelectionOption(
    val key: String,
    val label: String,
    val subtitle: String = "",
)

@Composable
private fun OptionListSubPage(
    title: String,
    footer: String,
    options: List<SelectionOption>,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onBack: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header") {
            SettingsTopBar(title = title, onBack = onBack)
        }

        item(key = "options") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsCard {
                    options.forEachIndexed { index, option ->
                        val selected = selectedKey.equals(option.key, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) AccentBlue.copy(alpha = 0.09f) else Color.Transparent)
                                .clickable { onSelect(option.key) }
                                .heightIn(min = 58.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.9f),
                                    fontSize = 16.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (option.subtitle.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = option.subtitle,
                                        color = SecondaryLabel,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(AccentBlue),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                        if (index < options.lastIndex) {
                            InsetDivider(startPadding = 16.dp)
                        }
                    }
                }
                if (footer.isNotBlank()) {
                    Text(
                        text = footer,
                        color = SecondaryLabel,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StorageLocationSubPage(
    activeLabel: String,
    activeDir: File,
    hasCustomFolder: Boolean,
    onFolderPicked: (Uri) -> Unit,
    onResetDefault: () -> Unit,
    onBack: () -> Unit,
) {
    val folderPicker = rememberLauncherForActivityResult(OpenDocumentTree()) { uri ->
        if (uri != null) onFolderPicked(uri)
    }
    val freeGb = remember(activeDir) {
        activeDir.usableSpace / (1024.0 * 1024.0 * 1024.0)
    }
    val totalGb = remember(activeDir) {
        (activeDir.totalSpace / (1024.0 * 1024.0 * 1024.0)).coerceAtLeast(1.0)
    }
    val usedFraction = remember(freeGb, totalGb) {
        ((totalGb - freeGb) / totalGb).toFloat().coerceIn(0f, 1f)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header") {
            SettingsTopBar(title = "Save Location", onBack = onBack)
        }

        item(key = "current") {
            SettingsSection(title = "CURRENT FOLDER") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AccentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = activeLabel,
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = activeDir.absolutePath,
                                color = SecondaryLabel,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color.White.copy(alpha = 0.12f)),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(usedFraction)
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(AccentBlue),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "%.1f GB free".format(freeGb),
                                color = AccentBlue,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = "%.0f GB total".format(totalGb),
                                color = SecondaryLabel,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }

        item(key = "actions") {
            SettingsSection(title = "FOLDER") {
                SettingsRow(
                    icon = Icons.Outlined.CreateNewFolder,
                    title = "Select Folder…",
                    titleColor = AccentBlue,
                    iconTint = AccentBlue,
                    iconBg = AccentBlue.copy(alpha = 0.14f),
                    onClick = { folderPicker.launch(null) },
                )
                if (hasCustomFolder) {
                    InsetDivider()
                    SettingsRow(
                        icon = Icons.Outlined.Folder,
                        title = "Reset to Default",
                        onClick = onResetDefault,
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoSubPage(
    title: String,
    sections: List<Pair<String, String>>,
    onBack: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(key = "header") {
            SettingsTopBar(title = title, onBack = onBack)
        }

        item(key = "body") {
            SettingsCard {
                sections.forEachIndexed { index, (heading, body) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = heading,
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = body,
                            color = SecondaryLabel,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                        )
                    }
                    if (index < sections.lastIndex) {
                        InsetDivider(startPadding = 16.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .applePressScale()
                .clip(CircleShape)
                .background(SurfaceElevated)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.displaySmall.copy(fontSize = 28.sp),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = SecondaryLabel,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            modifier = Modifier.padding(start = 12.dp),
        )
        SettingsCard(content = content)
    }
}

@Composable
private fun SettingsCard(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceCard)
            .border(0.5.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
        content = content,
    )
}

@Composable
private fun InsetDivider(startPadding: androidx.compose.ui.unit.Dp = 62.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startPadding),
        color = Hairline,
        thickness = 0.5.dp,
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    value: String = "",
    titleColor: Color = Color.White,
    iconTint: Color = Color.White,
    iconBg: Color = SurfaceElevated,
    showChevron: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 54.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp),
            )
        }

        Text(
            text = title,
            color = titleColor,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (value.isNotBlank()) {
            Text(
                text = value,
                color = SecondaryLabel,
                fontSize = 14.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 124.dp),
            )
        }

        if (showChevron) {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = SecondaryLabel,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .heightIn(min = 54.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(SurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }

        Text(
            text = title,
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )

        LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == 1.0f) "1.0×" else "${speed}×"
