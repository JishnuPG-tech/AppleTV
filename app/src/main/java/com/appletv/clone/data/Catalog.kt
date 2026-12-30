package com.appletv.clone.data

import androidx.compose.ui.graphics.Color

data class StreamVariant(
    val quality: String,       // e.g. "4K", "1080p", "720p", "480p"
    val codec: String = "",    // e.g. "DV · HDR · HEVC", "x265", "x264"
    val fileSize: Long = 0L,
    val fileSizeLabel: String = "", // e.g. "1.8 GB", "950 MB"
    val fileName: String = "",
    val streamUrl: String,
)

data class Episode(
    val number: Int,
    val title: String,
    val duration: String,
    val streamUrl: String? = null,
    val season: Int = 1,
    val overview: String? = null,
    val thumbnailUrl: String? = null,
    val airDate: String? = null,
    val variants: List<StreamVariant> = emptyList(),
)

data class CastMember(
    val name: String,
    val role: String,
    val profileUrl: String? = null,
)

data class WatchProviderInfo(
    val name: String,
    val logoUrl: String,
)

data class UpcomingEntry(
    val id: String,
    val tmdbId: Long,
    val kind: String, // "movie" | "tv"
    val title: String,
    val overview: String,
    val releaseDate: String,
    val region: String,
    val language: String,
    val genres: List<String>,
    val posterUrl: String?,
    val backdropUrl: String?,
    val popularity: Double,
    val providers: List<WatchProviderInfo> = emptyList(),
)

data class MediaItem(
    val id: String,
    val title: String,
    val eyebrow: String,
    val genre: String,
    val year: String,
    val rating: String,
    val badges: List<String>,
    val progress: Float,
    val gradientColors: List<Color>,
    val description: String,
    val episodes: List<Episode>,
    val imdbId: String? = null,
    val tmdbId: Long? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val streamUrl: String? = null,
    val language: String? = null,
    val variants: List<StreamVariant> = emptyList(),
    val runtime: String? = null,
    val cast: List<CastMember> = emptyList(),
    val providerName: String? = null,
    val providerLogoUrl: String? = null,
) {
    val isSeries: Boolean get() = genre.equals("Series", ignoreCase = true) || episodes.size > 1
}

enum class TvTab(val label: String) {
    HOME("Home"),
    ORIGINALS("TV+"),
    STORE("Upcoming"),
    LIBRARY("Library"),
    SEARCH("Search"),
}

val SampleCatalog: List<MediaItem> = emptyList()

val ExploreCategories = listOf(
    "Sci-Fi" to listOf(Color(0xFF0F172A), Color(0xFF2563EB)),
    "Drama" to listOf(Color(0xFF3F1D2E), Color(0xFFBE123C)),
    "Comedy" to listOf(Color(0xFF78350F), Color(0xFFF59E0B)),
    "Action" to listOf(Color(0xFF450A0A), Color(0xFFDC2626)),
)
