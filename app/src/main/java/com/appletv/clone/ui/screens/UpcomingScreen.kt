package com.appletv.clone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.appletv.clone.data.UpcomingReminderStore
import com.appletv.clone.data.WatchProviderInfo
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import com.appletv.clone.ui.components.applePressScale

private data class UpcomingEntry(
    val id: String,
    val title: String,
    val type: String, // "Movie" or "TV Show"
    val region: String, // "Hollywood" or "Malayalam"
    val genres: String,
    val releaseBadge: String,
    val providerHint: String,
    val overview: String,
    val gradient: List<Color>,
    val posterUrl: String? = null,
    val providers: List<com.appletv.clone.data.WatchProviderInfo> = emptyList(),
)

@Composable
internal fun StoreScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        if (state.upcomingItems.isEmpty()) vm.refreshUpcoming()
    }
    val upcomingItems = remember(state.upcomingItems) {
        if (state.upcomingItems.isNotEmpty()) {
            state.upcomingItems.map { u ->
                val provText = if (u.providers.isNotEmpty()) {
                    u.providers.joinToString(" · ") { it.name }
                } else {
                    "Theatrical · Expected OTT TBA"
                }
                val regionLabel = when (u.language.lowercase()) {
                    "ml" -> "Malayalam"
                    "hi" -> "Hindi"
                    "ta" -> "Tamil"
                    "te" -> "Telugu"
                    else -> "Hollywood"
                }
                UpcomingEntry(
                    id = u.id,
                    title = u.title,
                    type = if (u.kind == "tv") "TV Show" else "Movie",
                    region = regionLabel,
                    genres = u.genres.joinToString(" · ").ifBlank { if (u.kind == "tv") "Series" else "Movie" },
                    releaseBadge = u.releaseDate.let { raw ->
                        val p = raw.split("-")
                        if (p.size == 3) "${p[2]}-${p[1]}-${p[0]}" else raw.ifBlank { "COMING SOON" }
                    },
                    providerHint = provText,
                    overview = u.overview.ifBlank {
                        val prov = u.providers.firstOrNull()?.name
                        val kindWord = if (u.kind == "tv") "series" else "movie"
                        val genreWord = u.genres.joinToString(" & ").lowercase().takeIf { it.isNotBlank() }?.let { "$it " }.orEmpty()
                        val onPart = prov?.let { " on $it" }.orEmpty()
                        val datePart = u.releaseDate.takeIf { it.isNotBlank() }?.let { ", premiering $it" }.orEmpty()
                        "Upcoming $regionLabel $genreWord$kindWord$onPart$datePart."
                    },
                    gradient = listOf(Color(0xFF141416), Color(0xFF242428), Color(0xFF141416)),
                    posterUrl = u.posterUrl,
                    providers = u.providers,
                )
            }
        } else {
            emptyList()
        }
    }

    val filters = listOf("All", "OTT", "Movies", "TV Shows", "Malayalam", "Tamil", "Hindi", "Hollywood")
    var selectedFilter by remember { mutableStateOf("All") }
    val remindedIds = state.remindedUpcomingIds
    var selectedUpcoming by remember { mutableStateOf<UpcomingEntry?>(null) }

    val filtered = remember(selectedFilter, upcomingItems) {
        when (selectedFilter) {
            "OTT" -> upcomingItems.filter { it.providers.isNotEmpty() || it.type == "TV Show" }
            "Movies" -> upcomingItems.filter { it.type == "Movie" }
            "TV Shows" -> upcomingItems.filter { it.type == "TV Show" }
            "Malayalam" -> upcomingItems.filter { it.region == "Malayalam" }
            "Tamil" -> upcomingItems.filter { it.region == "Tamil" }
            "Hindi" -> upcomingItems.filter { it.region == "Hindi" }
            "Hollywood" -> upcomingItems.filter { it.region == "Hollywood" }
            else -> upcomingItems
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                ScreenHeader("Upcoming", vm::openProfile)
                Spacer(Modifier.height(6.dp))
                // Outlined filter pills matching Apple TV+ tab exactly
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filters) { label ->
                        val active = label == selectedFilter
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color(0xFF4A4858) else Color.Transparent)
                                .border(
                                    width = 1.dp,
                                    color = if (active) Color.Transparent else Color.White.copy(alpha = 0.28f),
                                    shape = CircleShape,
                                )
                                .clickable { selectedFilter = label }
                                .padding(horizontal = 18.dp, vertical = 7.dp),
                        ) {
                            Text(
                                text = label,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }

        // Clean 2-column poster grid matching Apple TV+ tab pixel-for-pixel
        items(filtered.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { entry ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .applePressScale()
                            .clickable { selectedUpcoming = entry },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.67f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(entry.gradient)),
                        ) {
                            if (!entry.posterUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = entry.posterUrl,
                                    contentDescription = entry.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    text = entry.title,
                                    color = Color.White.copy(alpha = 0.9f),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(14.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = entry.title,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }

    // Same Apple TV-style detail sheet when clicking any upcoming poster
    val activeEntry = selectedUpcoming
    if (activeEntry != null) {
        val isReminded = activeEntry.id in remindedIds
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { selectedUpcoming = null },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding(),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                        .background(appleSkeletonBrush()),
                ) {
                    if (!activeEntry.posterUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = activeEntry.posterUrl,
                            contentDescription = activeEntry.title,
                            contentScale = ContentScale.Crop,
                            alignment = Alignment.TopCenter,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.45f to Color.Transparent,
                                    1f to Color.Black,
                                ),
                            ),
                    )
                    // Floating circular glass back button
                    Box(
                        modifier = Modifier
                            .statusBarsPadding()
                            .padding(16.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable { selectedUpcoming = null }
                            .align(Alignment.TopStart),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.ChevronLeft, contentDescription = "Back", tint = Color.White, modifier = Modifier.size(26.dp))
                    }
                    // Centered title + genre subtitle matching Apple TV detail design
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = activeEntry.title,
                            color = Color.White,
                            style = MaterialTheme.typography.headlineMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${activeEntry.type} · ${activeEntry.genres}",
                            color = Color.White.copy(alpha = 0.82f),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                    Button(
                        onClick = {
                            vm.toggleUpcomingReminder(context, activeEntry.id, activeEntry.title, activeEntry.releaseBadge)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isReminded) Color.White.copy(alpha = 0.18f) else Color.White,
                            contentColor = if (isReminded) Color.White else Color.Black,
                        ),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(48.dp).applePressScale(),
                    ) {
                        Icon(
                            imageVector = if (isReminded) Icons.Filled.Check else Icons.Filled.Notifications,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isReminded) "Reminder Set" else "Remind Me",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Spacer(Modifier.height(18.dp))
                    com.appletv.clone.ui.components.ExpandableDescription(activeEntry.overview)
                    Spacer(Modifier.height(22.dp))

                    // Release & OTT details card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1C1C1E))
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Release", color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
                            Text(activeEntry.releaseBadge, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Platform",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 14.sp,
                                maxLines = 1,
                                softWrap = false,
                            )
                            if (activeEntry.providers.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    activeEntry.providers.take(3).forEach { prov ->
                                        AsyncImage(
                                            model = prov.logoUrl,
                                            contentDescription = prov.name,
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .height(22.dp)
                                                .widthIn(max = 96.dp),
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    "TBA",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Region", color = Color.White.copy(alpha = 0.55f), fontSize = 14.sp)
                            Text(activeEntry.region, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}
