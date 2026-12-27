package com.appletv.clone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.appletv.clone.ui.AppleTvUiState
import com.appletv.clone.ui.AppleTvViewModel
import dev.liquiddroid.compose.LiquidButton
import dev.liquiddroid.liquid.ButtonStyle

@Composable
internal fun OriginalsScreen(state: AppleTvUiState, vm: AppleTvViewModel) {
    val genres = remember {
        listOf("All", "Series", "Sci-Fi", "Drama", "Comedy", "Action", "Thriller", "Horror", "Animation")
    }
    val filtered = remember(state.selectedGenre, state.catalog) {
        when (state.selectedGenre) {
            "All" -> state.catalog
            "Series" -> state.catalog.filter {
                it.genre.startsWith("Series", ignoreCase = true) || it.episodes.size > 1
            }
            "Sci-Fi" -> state.catalog.filter {
                it.genre.contains("Sci-Fi", ignoreCase = true) ||
                    it.genre.contains("Science Fiction", ignoreCase = true) ||
                    it.genre.contains("Sci", ignoreCase = true)
            }
            else -> state.catalog.filter {
                it.genre.contains(state.selectedGenre, ignoreCase = true)
            }
        }
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 110.dp)) {
        item { ScreenHeader("Apple TV+", vm::openProfile) }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(genres) { genre ->
                    val selected = state.selectedGenre == genre
                    LiquidButton(
                        title = genre,
                        onClick = { vm.selectGenre(genre) },
                        style = if (selected) ButtonStyle.Prominent else ButtonStyle.Regular,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        items(filtered.chunked(2)) { pair ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                pair.forEach { item ->
                    MediaCard(
                        item = item,
                        tall = true,
                        showProgress = false,
                        rank = null,
                        modifier = Modifier.weight(1f),
                    ) { vm.openDetail(item) }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}
