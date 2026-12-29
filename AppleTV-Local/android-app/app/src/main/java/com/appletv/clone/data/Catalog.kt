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
)

enum class TvTab(val label: String) {
    HOME("Home"),
    ORIGINALS("TV+"),
    STORE("Upcoming"),
    LIBRARY("Library"),
    SEARCH("Search"),
}

val SampleCatalog = listOf(
    MediaItem(
        id = "severance",
        title = "Severance",
        eyebrow = "APPLE ORIGINAL · SCI-FI",
        genre = "Sci-Fi",
        year = "2025",
        rating = "TV-MA",
        badges = listOf("4K", "Dolby Vision", "Atmos"),
        progress = 0.68f,
        gradientColors = listOf(Color(0xFF0B1B2B), Color(0xFF1D4E68), Color(0xFF3A7CA5)),
        description = "Mark leads a team of office workers whose memories have been surgically divided between their work and personal lives.",
        episodes = listOf(
            Episode(1, "Good News About Hell", "57m"),
            Episode(2, "Half Loop", "55m"),
            Episode(3, "In Perpetuity", "44m"),
        ),
    ),
    MediaItem(
        id = "ted-lasso",
        title = "Ted Lasso",
        eyebrow = "APPLE ORIGINAL · COMEDY",
        genre = "Comedy",
        year = "2024",
        rating = "TV-MA",
        badges = listOf("4K", "HDR", "Atmos"),
        progress = 0.35f,
        gradientColors = listOf(Color(0xFF1B4332), Color(0xFF2D6A4F), Color(0xFF52B788)),
        description = "American college football coach Ted Lasso heads to London to manage AFC Richmond despite having zero soccer experience.",
        episodes = listOf(
            Episode(1, "Pilot", "30m"),
            Episode(2, "Biscuits", "31m"),
            Episode(3, "Trent Crimm", "32m"),
        ),
    ),
    MediaItem(
        id = "silo",
        title = "Silo",
        eyebrow = "APPLE ORIGINAL · THRILLER",
        genre = "Sci-Fi",
        year = "2025",
        rating = "TV-MA",
        badges = listOf("4K", "Dolby Vision"),
        progress = 0.82f,
        gradientColors = listOf(Color(0xFF1C1917), Color(0xFF44403C), Color(0xFF78716C)),
        description = "In a ruined and toxic future, thousands live in a giant silo deep underground with strict rules they believe protect them.",
        episodes = listOf(
            Episode(1, "Freedom Day", "59m"),
            Episode(2, "Holston's Pick", "48m"),
        ),
    ),
    MediaItem(
        id = "foundation",
        title = "Foundation",
        eyebrow = "APPLE ORIGINAL · EPIC",
        genre = "Sci-Fi",
        year = "2025",
        rating = "TV-14",
        badges = listOf("4K", "Dolby Vision", "Atmos"),
        progress = 0.14f,
        gradientColors = listOf(Color(0xFF1E1B4B), Color(0xFF4338CA), Color(0xFF818CF8)),
        description = "A band of exiles discover that the only way to save the Galactic Empire from destruction is to defy it.",
        episodes = listOf(
            Episode(1, "The Emperor's Peace", "69m"),
            Episode(2, "Preparing to Live", "61m"),
        ),
    ),
    MediaItem(
        id = "slow-horses",
        title = "Slow Horses",
        eyebrow = "APPLE ORIGINAL · DRAMA",
        genre = "Drama",
        year = "2025",
        rating = "TV-MA",
        badges = listOf("4K", "HDR"),
        progress = 0.50f,
        gradientColors = listOf(Color(0xFF27272A), Color(0xFF52525B), Color(0xFFA1A1AA)),
        description = "A dysfunctional team of MI5 agents navigates the espionage world's smoke and mirrors to defend England from sinister forces.",
        episodes = listOf(
            Episode(1, "Failure's Contagious", "53m"),
            Episode(2, "Work Drinks", "49m"),
        ),
    ),
    MediaItem(
        id = "apex-velocity",
        title = "Apex Velocity",
        eyebrow = "STORE · 4K PREMIERE",
        genre = "Action",
        year = "2025",
        rating = "PG-13",
        badges = listOf("4K", "Atmos"),
        progress = 0f,
        gradientColors = listOf(Color(0xFF450A0A), Color(0xFF991B1B), Color(0xFFEF4444)),
        description = "A veteran driver returns to the grid for one last shot at glory alongside an ambitious rookie teammate.",
        episodes = listOf(Episode(1, "Feature Film", "2h 18m")),
    ),
)

val ExploreCategories = listOf(
    "Sci-Fi" to listOf(Color(0xFF0F172A), Color(0xFF2563EB)),
    "Drama" to listOf(Color(0xFF3F1D2E), Color(0xFFBE123C)),
    "Comedy" to listOf(Color(0xFF78350F), Color(0xFFF59E0B)),
    "Action" to listOf(Color(0xFF450A0A), Color(0xFFDC2626)),
)
