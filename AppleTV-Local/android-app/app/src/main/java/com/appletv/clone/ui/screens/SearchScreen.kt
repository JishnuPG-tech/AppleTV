package com.appletv.clone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.appletv.clone.data.ExploreCategories
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import dev.liquiddroid.compose.GlassSymbol
import dev.liquiddroid.compose.LiquidIconButton
import dev.liquiddroid.compose.LiquidMenu
import dev.liquiddroid.compose.LiquidMenuItem
import dev.liquiddroid.compose.LiquidPane
import dev.liquiddroid.compose.LiquidSegments

@Composable
internal fun SearchScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    var filterTab by remember { mutableStateOf("Top Results") }
    val q = state.searchQuery.trim()
    val rawHits = remember(q, state.catalog) {
        if (q.isEmpty()) emptyList() else state.catalog.filter {
            it.title.contains(q, ignoreCase = true) || it.genre.contains(q, ignoreCase = true)
        }
    }
    val hits = remember(filterTab, rawHits) {
        when (filterTab) {
            "TV Shows" -> rawHits.filter { it.genre.equals("Series", ignoreCase = true) || it.episodes.size > 1 }
            "Movies" -> rawHits.filter { !it.genre.equals("Series", ignoreCase = true) && it.episodes.size <= 1 }
            else -> rawHits
        }
    }
    val filterItems = remember {
        listOf(
            "Top Results" to "Top Results",
            "TV Shows" to "TV Shows",
            "Movies" to "Movies",
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Color.Black),
        contentPadding = PaddingValues(bottom = 110.dp),
    ) {
        item { ScreenHeader("Search") }
        item {
            LiquidPane(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = vm::updateSearch,
                    placeholder = { Text("Shows, Movies, and More") },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { vm.updateSearch("") }) {
                                Icon(
                                    imageVector = androidx.compose.material.icons.Icons.Filled.Close,
                                    contentDescription = "Clear search",
                                    tint = Color.White.copy(alpha = 0.72f),
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Transparent,
                        unfocusedBorderColor = Color.Transparent,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Spacer(Modifier.height(12.dp))
        }
        if (q.isNotEmpty()) {
            item {
                LiquidSegments(
                    items = filterItems,
                    selected = filterTab,
                    onSelected = { filterTab = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
                Spacer(Modifier.height(8.dp))
            }
            items(hits, key = { it.id }) { item ->
                val isSeries = item.genre.equals("Series", ignoreCase = true) || item.episodes.size > 1
                var menuExpanded by remember(item.id) { mutableStateOf(false) }
                val inWatchlist = item.id in state.watchlistIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { vm.openDetail(item) }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 52.dp, height = 72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(appleSkeletonBrush()),
                    ) {
                        if (!item.posterUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = item.posterUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "${if (isSeries) "TV Show" else "Movie"} · ${item.genre}",
                            color = Color.White.copy(alpha = 0.55f),
                            fontSize = 13.sp,
                            maxLines = 1,
                        )
                    }
                    LiquidMenu(
                        expanded = menuExpanded,
                        onExpandedChange = { menuExpanded = it },
                        itemCount = 3,
                        anchor = { open ->
                            LiquidIconButton(
                                symbol = GlassSymbol.More,
                                contentDescription = "More options",
                                onClick = open,
                            )
                        },
                    ) { layer, close ->
                        LiquidMenuItem(
                            title = "Play",
                            backdrop = layer,
                            onClick = {
                                vm.openPlayer(item)
                                close()
                            },
                        )
                        LiquidMenuItem(
                            title = if (inWatchlist) "Remove from Library" else "Add to Library",
                            backdrop = layer,
                            onClick = {
                                vm.toggleWatchlist(item.id)
                                close()
                            },
                        )
                        LiquidMenuItem(
                            title = "View Details",
                            backdrop = layer,
                            onClick = {
                                vm.openDetail(item)
                                close()
                            },
                        )
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.09f), modifier = Modifier.padding(start = 82.dp, end = 16.dp))
            }
        } else {
            item { RailTitle("Explore Categories") }
            items(ExploreCategories.chunked(2)) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    pair.forEach { (name, colors) ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(76.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Brush.linearGradient(colors))
                                .clickable { vm.updateSearch(name) }
                                .padding(12.dp),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(name, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
