package com.appletv.clone.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.appletv.clone.data.ApiConfig
import com.appletv.clone.data.ParallelDownloader
import com.appletv.clone.data.SettingsStore

private val Card = Color(0xFF1C1C1E)
private val Line = Color(0xFF2C2C2E)
private val Muted = Color(0xFFAEAEB2)
private val Accent = Color(0xFF0A84FF)
private val Danger = Color(0xFFFF6961)

@Composable
internal fun SettingsHome(onOpen: (String) -> Unit, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val config = remember { ApiConfig(context) }
    val downloads by ParallelDownloader.downloads.collectAsState()
    var speed by remember { mutableFloatStateOf(SettingsStore.speed(context)) }
    var audio by remember { mutableStateOf(SettingsStore.audioLanguage(context)) }
    var quality by remember { mutableStateOf(SettingsStore.quality(context)) }
    var wifiOnly by remember { mutableStateOf(SettingsStore.wifiOnly(context)) }
    var alerts by remember { mutableStateOf(config.notifDownloads) }
    var reminders by remember { mutableStateOf(config.notifReminders) }
    var confirmDelete by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableStateOf(false) }
    val usedMb = downloads.values.sumOf { it.downloadedBytes } / (1024 * 1024)
    val debuggable = context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0

    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Group("Account") {
            Action(config.profileName.ifBlank { "Your account" }, config.userEmail) { onOpen("account") }
        }
        Group("Playback") {
            Choice("Default speed", listOf(1f to "1×", 1.25f to "1.25×", 1.5f to "1.5×"), speed) {
                speed = it; SettingsStore.setSpeed(context, it)
            }
            Choice("Audio language", listOf("" to "Auto", "en" to "English", "ml" to "Malayalam", "ta" to "Tamil", "hi" to "Hindi"), audio) {
                audio = it; SettingsStore.setAudioLanguage(context, it)
            }
        }
        Group("Downloads") {
            Choice("Preferred quality", listOf("4K" to "4K", "1080p" to "1080p", "720p" to "720p"), quality) {
                quality = it; SettingsStore.setQuality(context, it)
            }
            Toggle("Wi-Fi only", "Pause downloads on metered networks", wifiOnly) {
                wifiOnly = it; SettingsStore.setWifiOnly(context, it)
            }
            Action("Delete all downloads", "${downloads.size} items · $usedMb MB", Danger) {
                if (downloads.isNotEmpty()) confirmDelete = true
            }
        }
        Group("Notifications") {
            Toggle("Download progress", "Progress and completion alerts", alerts) { alerts = it; config.notifDownloads = it }
            Toggle("Release reminders", "For titles you asked to be reminded of", reminders) { reminders = it; config.notifReminders = it }
            Action("System notification settings", "Permission, sound and vibration") {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }
        Group("Storage") {
            Action("Clear image cache", if (cacheCleared) "Cleared" else "Posters will load again") {
                val loader = coil.Coil.imageLoader(context)
                loader.memoryCache?.clear()
                @OptIn(coil.annotation.ExperimentalCoilApi::class)
                loader.diskCache?.clear()
                cacheCleared = true
            }
        }
        Group("About") {
            Action("Privacy policy", "How your data is handled") { onOpen("privacy") }
            Action("Licenses", "TMDB, JustWatch and open source") { onOpen("licenses") }
            val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
            Action("Version", version) {}
            if (debuggable) Action("Server (debug)", config.baseUrl) { onOpen("server") }
        }
        Spacer(Modifier.height(20.dp))
        TextButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp)).background(Card)) {
            Text("Sign out", color = Danger, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete all downloads?") },
            text = { Text("All downloaded and unfinished videos will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    downloads.keys.toList().forEach { ParallelDownloader.cancel(context, it) }
                    confirmDelete = false
                }) { Text("Delete", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, color = Muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Card), content = content)
}

@Composable
private fun Labels(title: String, sub: String, color: Color = Color.White, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        if (sub.isNotBlank()) Text(sub, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun Action(title: String, sub: String, color: Color = Color.White, onClick: () -> Unit) {
    Labels(title, sub, color, Modifier.fillMaxWidth().clickable(onClick = onClick).padding(14.dp))
}

@Composable
private fun Toggle(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Labels(title, sub, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedTrackColor = Accent))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(14.dp)) {
        Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (value, label) ->
                FilterChip(
                    selected = value == selected,
                    onClick = { onSelect(value) },
                    label = { Text(label) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = Line, labelColor = Color.White,
                        selectedContainerColor = Accent, selectedLabelColor = Color.White,
                    ),
                )
            }
        }
    }
}
