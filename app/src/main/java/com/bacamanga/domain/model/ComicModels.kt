package com.bacamanga.domain.model

import androidx.compose.runtime.Immutable

enum class ComicCategory(val label: String, val languageCodes: List<String>) {
    SEMUA("Semua", emptyList()),
    MANGA("Manga", listOf("ja")),
    MANHWA("Manhwa", listOf("ko")),
    MANHUA("Manhua", listOf("zh", "zh-hk")),
    OTHER("Lainnya", emptyList());

    companion object {
        fun fromOriginalLanguage(lang: String?): ComicCategory {
            return when (lang?.lowercase()) {
                "ja" -> MANGA
                "ko" -> MANHWA
                "zh", "zh-hk" -> MANHUA
                else -> OTHER
            }
        }
    }
}

enum class ComicStatus(val apiValue: String, val label: String) {
    ONGOING("ongoing", "Ongoing"),
    COMPLETED("completed", "Completed"),
    HIATUS("hiatus", "Hiatus"),
    CANCELLED("cancelled", "Dibatalkan"),
    UNKNOWN("", "Tidak Diketahui");

    companion object {
        fun fromApi(value: String?): ComicStatus {
            return entries.firstOrNull { it.apiValue == value?.lowercase() } ?: UNKNOWN
        }
    }
}

enum class SortOption(val label: String, val orderKey: String, val orderDirection: String) {
    POPULAR("Terpopuler", "followedCount", "desc"),
    LATEST("Update Terbaru", "latestUploadedChapter", "desc"),
    RELEVANCE("Relevansi", "relevance", "desc"),
    RATING("Rating Tertinggi", "rating", "desc")
}

enum class ImageQuality(val label: String, val description: String) {
    DATA_SAVER("Data Saver", "Hemat Kuota"),
    ORIGINAL("Original", "Kualitas Maksimal")
}

enum class ThemeMode(val label: String) {
    LIGHT("Light"),
    DARK("Dark"),
    SYSTEM("System Default")
}

@Immutable
data class GenreTag(
    val id: String,
    val name: String
)

@Immutable
data class LatestChapterInfo(
    val chapterId: String,
    val chapterNumber: String,
    val chapterTitle: String?,
    val chapterLanguage: String,
    val publishedAt: String,
    val scanlationGroup: String?,
    val pagesCount: Int
)

@Immutable
data class ComicSummary(
    val id: String,
    val title: String,
    val coverUrl: String?,
    val status: ComicStatus,
    val category: ComicCategory,
    val genres: List<String>,
    val latestChapter: String?,
    val contentRating: String?,
    val followsCount: Int? = null,
    val rating: Double? = null,
    val latestChapterInfo: LatestChapterInfo? = null
) {
    val hasValidIndonesianChapter: Boolean
        get() = id.isNotBlank() &&
            latestChapterInfo != null &&
            latestChapterInfo.chapterId.isNotBlank() &&
            latestChapterInfo.chapterLanguage.equals("id", ignoreCase = true) &&
            latestChapterInfo.pagesCount > 0
}

@Immutable
data class ComicDetail(
    val id: String,
    val title: String,
    val altTitles: List<String>,
    val description: String,
    val coverUrl: String?,
    val author: String,
    val artist: String,
    val genres: List<String>,
    val status: ComicStatus,
    val category: ComicCategory,
    val contentRating: String,
    val year: Int?,
    val followsCount: Int?,
    val rating: Double?
)

@Immutable
data class ChapterItem(
    val id: String,
    val chapterNumber: String,
    val volume: String?,
    val title: String?,
    val scanlationGroup: String?,
    val publishedAt: String,
    val pagesCount: Int,
    val externalUrl: String? = null
) {
    val displayTitle: String
        get() {
            val ch = if (chapterNumber.isBlank()) "Oneshot" else "Chapter $chapterNumber"
            return if (!title.isNullOrBlank()) "$ch — $title" else ch
        }
}

@Immutable
data class ChapterPages(
    val chapterId: String,
    val imageUrls: List<String>,
    val quality: ImageQuality
)
