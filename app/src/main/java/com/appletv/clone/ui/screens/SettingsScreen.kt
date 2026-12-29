package com.appletv.clone.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appletv.clone.data.ApiConfig
import com.appletv.clone.data.SettingsStore
import com.appletv.clone.ui.components.applePressScale
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSwitch
import dev.liquiddroid.liquid.ButtonStyle

private val MutedText = Color(0xFFAEAEB2)
private val AccentBlue = Color(0xFF0A84FF)
private val DangerRed = Color(0xFFFF453A)
private val CardBg = Color(0xFF1C1C1E)
private val LineDivider = Color(0xFF2C2C2E)

/**
 * Premium Apple TV Glassmorphic Settings Screen built with LiquidDroid primitives.
 * Provides clean, structured, section-by-section Liquid Glass cards with instant
 * preference synchronization.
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
    var activeModal by remember { mutableStateOf<String?>(null) }

    BackHandler {
        if (activeModal != null) activeModal = null else onClose()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .applePressScale()
                            .clip(CircleShape)
                            .background(Color(0xFF2C2C2E))
                            .clickable { onClose() },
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
                        text = "Settings",
                        color = Color.White,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                    )
                }

                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .applePressScale()
                        .clip(CircleShape)
                        .background(Color(0xFF2C2C2E))
                        .clickable { activeModal = "about" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Info,
                        contentDescription = "About",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // SECTION 1: ACCOUNT & PROFILE
            SettingsSectionHeader("ACCOUNT & PROFILE")
            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                AccountProfileContent(
                    name = name,
                    email = email,
                    photo = photo,
                    onName = onName,
                    onPhoto = onPhoto,
                )
            }

            // SECTION 2: PLAYBACK & AUDIO
            SettingsSectionHeader("PLAYBACK & AUDIO")
            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                PlaybackAudioContent(context = context)
            }

            // SECTION 3: NOTIFICATIONS & ALERTS
            SettingsSectionHeader("NOTIFICATIONS & ALERTS")
            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                NotificationsContent(context = context, config = config)
            }

            // SECTION 4: STORAGE & CACHE
            SettingsSectionHeader("STORAGE & CACHE")
            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                StorageCacheContent(context = context)
            }

            // SECTION 5: PRIVACY & LEGAL
            SettingsSectionHeader("PRIVACY & LEGAL")
            LiquidPane(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    SettingsRowAction(
                        icon = Icons.Outlined.Shield,
                        title = "Privacy Policy",
                        subtitle = "Your profile and watch progress stay private",
                        onClick = { activeModal = "privacy" },
                    )
                    HorizontalDivider(color = LineDivider, thickness = 0.5.dp)
                    SettingsRowAction(
                        icon = Icons.Outlined.Code,
                        title = "Open Source Licenses",
                        subtitle = "TMDB, JustWatch, Media3, LibVLC & Coil",
                        onClick = { activeModal = "licenses" },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Sign Out Button
            var confirmSignOut by remember { mutableStateOf(false) }
            LiquidButton(
                title = "Sign Out",
                onClick = { confirmSignOut = true },
                style = ButtonStyle.Destructive,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            )

            if (confirmSignOut) {
                AlertDialog(
                    onDismissRequest = { confirmSignOut = false },
                    containerColor = CardBg,
                    title = { Text("Sign Out?", color = Color.White, fontWeight = FontWeight.Bold) },
                    text = { Text("Are you sure you want to sign out? Your local watch progress will remain saved on this device.", color = MutedText) },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmSignOut = false
                            onSignOut()
                        }) {
                            Text("Sign Out", color = DangerRed, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmSignOut = false }) {
                            Text("Cancel", color = Color.White)
                        }
                    },
                )
            }
        }

        // Modals (About, Privacy, Licenses)
        when (activeModal) {
            "privacy" -> SettingsModalDialog(
                title = "Privacy Policy",
                onDismiss = { activeModal = null },
            ) {
                Text(
                    text = "Your Data Belongs To You",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Your profile name, photo, watchlist, and offline downloads are saved strictly on your local phone storage.\n\nAccount authentication and watch progress are synced with your streaming server. No personal data, tracking cookies, or viewing history is sold or shared with third parties.",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
            "licenses" -> SettingsModalDialog(
                title = "Licenses & Attribution",
                onDismiss = { activeModal = null },
            ) {
                Text("TMDB & JustWatch", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "This application uses the TMDB API for metadata enrichment but is not endorsed or certified by TMDB. Streaming provider logos and links are provided by JustWatch.",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = LineDivider)
                Spacer(Modifier.height(14.dp))
                Text("Open Source Tech Stack", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Kotlin · Jetpack Compose · AndroidX Media3 ExoPlayer · LibVLC Native · LiquidDroid · Coil · Rust Axum · Grammers MTProto",
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                )
            }
            "about" -> SettingsModalDialog(
                title = "About Apple TV",
                onDismiss = { activeModal = null },
            ) {
                val version = runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrDefault("2.4.0")
                Text("Apple TV Streaming Platform", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text("Version $version (Build 2026.12)", color = AccentBlue, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "High-performance native streaming platform with 120 FPS glassmorphic UI, local Rust MTProto video engine, and offline download support.",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(text: String) {
    Text(
        text = text,
        color = MutedText,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp),
    )
}

@Composable
private fun AccountProfileContent(
    name: String,
    email: String,
    photo: String,
    onName: (String) -> Unit,
    onPhoto: (String) -> Unit,
) {
    val context = LocalContext.current
    var nameDraft by remember(name) { mutableStateOf(name) }
    var isEditingName by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            runCatching {
                val dest = java.io.File(context.filesDir, "profile_avatar_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                context.filesDir.listFiles { f -> f.name.startsWith("profile_avatar_") && f != dest }?.forEach { it.delete() }
                onPhoto(Uri.fromFile(dest).toString())
            }
        }
    }

    val initials = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "TV" }

    Column(
        modifier = Modifier.padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Avatar
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF0A84FF), Color(0xFF5E5CE6))))
                    .border(1.5.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                    .clickable {
                        photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (photo.isNotBlank()) {
                    AsyncImage(
                        model = photo,
                        contentDescription = "Profile Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        text = initials,
                        color = Color.White,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name.ifBlank { "User Account" },
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = email.ifBlank { "Not signed in" },
                    color = MutedText,
                    fontSize = 13.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(AccentBlue.copy(alpha = 0.18f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = "Apple TV+ Subscriber · Active",
                        color = AccentBlue,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = LineDivider)
        Spacer(Modifier.height(14.dp))

        // Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = { photoPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                shape = CircleShape,
                modifier = Modifier.weight(1f).height(42.dp),
            ) {
                Icon(Icons.Outlined.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (photo.isNotBlank()) "Change Photo" else "Upload Photo", fontSize = 13.sp)
            }

            if (photo.isNotBlank()) {
                OutlinedButton(
                    onClick = { onPhoto("") },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                    border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.4f)),
                    shape = CircleShape,
                    modifier = Modifier.height(42.dp),
                ) {
                    Text("Remove", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (isEditingName) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it.take(40) },
                    singleLine = true,
                    label = { Text("Display Name", color = MutedText) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = LineDivider,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        if (nameDraft.isNotBlank()) {
                            onName(nameDraft.trim())
                            isEditingName = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(54.dp),
                ) {
                    Text("Save", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .clickable { isEditingName = true }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Display Name", color = MutedText, fontSize = 11.5.sp)
                    Text(name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
                Icon(Icons.Outlined.Edit, contentDescription = "Edit Name", tint = MutedText, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun PlaybackAudioContent(context: android.content.Context) {
    var speed by remember { mutableFloatStateOf(SettingsStore.speed(context)) }
    var audioLang by remember { mutableStateOf(SettingsStore.audioLanguage(context)) }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        // Default Playback Speed
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Default Playback Speed", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(1.0f to "1.0×", 1.25f to "1.25×", 1.5f to "1.5×", 2.0f to "2.0×").forEach { (v, label) ->
                    val selected = speed == v
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .applePressScale()
                            .clip(CircleShape)
                            .background(if (selected) AccentBlue else Color(0xFF2C2C2E))
                            .clickable {
                                speed = v
                                SettingsStore.setSpeed(context, v)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 13.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = LineDivider, thickness = 0.5.dp)

        // Preferred Audio Language
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Preferred Audio Language", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(10.dp))
            val languages = listOf("" to "Auto", "en" to "English", "ml" to "Malayalam", "ta" to "Tamil", "hi" to "Hindi")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                languages.forEach { (code, label) ->
                    val selected = audioLang == code
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .applePressScale()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) AccentBlue else Color(0xFF2C2C2E))
                            .clickable {
                                audioLang = code
                                SettingsStore.setAudioLanguage(context, code)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = LineDivider, thickness = 0.5.dp)

        // Spatial Audio Switch
        var spatialAudio by remember { mutableStateOf(true) }
        SettingsRowSwitch(
            title = "Spatial Audio & Dolby Atmos",
            subtitle = "Enable immersive 3D surround sound decoding",
            checked = spatialAudio,
            onCheckedChange = { spatialAudio = it },
        )
    }
}

@Composable
private fun NotificationsContent(context: android.content.Context, config: ApiConfig) {
    var notifProgress by remember { mutableStateOf(config.notifDownloads) }
    var notifReminders by remember { mutableStateOf(config.notifReminders) }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        SettingsRowSwitch(
            title = "Download Progress Alerts",
            subtitle = "Show progress & completion alerts in status bar",
            checked = notifProgress,
            onCheckedChange = {
                notifProgress = it
                config.notifDownloads = it
            },
        )
        HorizontalDivider(color = LineDivider, thickness = 0.5.dp)
        SettingsRowSwitch(
            title = "Upcoming Release Reminders",
            subtitle = "Notify when titles you tapped Remind Me on release",
            checked = notifReminders,
            onCheckedChange = {
                notifReminders = it
                config.notifReminders = it
            },
        )
        HorizontalDivider(color = LineDivider, thickness = 0.5.dp)
        SettingsRowAction(
            icon = Icons.Outlined.Notifications,
            title = "System Notification Settings",
            subtitle = "Manage app permissions, sound & vibration",
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            },
        )
    }
}

@Composable
private fun StorageCacheContent(context: android.content.Context) {
    var cacheCleared by remember { mutableStateOf(false) }

    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        SettingsRowAction(
            icon = Icons.Outlined.CleaningServices,
            title = "Clear Image & Poster Cache",
            subtitle = if (cacheCleared) "Cache purged successfully" else "Frees memory and re-downloads artwork",
            onClick = {
                runCatching {
                    val loader = coil.Coil.imageLoader(context)
                    loader.memoryCache?.clear()
                    @OptIn(coil.annotation.ExperimentalCoilApi::class)
                    loader.diskCache?.clear()
                    cacheCleared = true
                }
            },
        )
    }
}

@Composable
private fun SettingsRowSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, color = MutedText, fontSize = 12.5.sp)
        }
        LiquidSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SettingsRowAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    titleColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = titleColor,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = titleColor, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = MutedText, fontSize = 12.sp)
            }
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MutedText,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun SettingsModalDialog(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.76f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(CardBg)
                    .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                    .clickable(enabled = false) {}
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.height(16.dp))
                content()
            }
        }
    }
}
