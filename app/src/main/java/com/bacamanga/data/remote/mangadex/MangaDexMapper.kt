package com.bacamanga.data.remote.mangadex

import com.bacamanga.core.DateFormatter
import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ChapterPages
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicDetail
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.domain.model.GenreTag
import com.bacamanga.domain.model.ImageQuality
import com.bacamanga.domain.model.LatestChapterInfo

object MangaDexMapper {

    fun extractTitle(titleMap: Map<String, String>, altTitles: List<Map<String, String>> = emptyList()): String {
        titleMap["id"]?.takeIf { it.isNotBlank() }?.let { return it }
        titleMap["en"]?.takeIf { it.isNotBlank() }?.let { return it }
        titleMap["ja-ro"]?.takeIf { it.isNotBlank() }?.let { return it }
        titleMap["ko-ro"]?.takeIf { it.isNotBlank() }?.let { return it }
        titleMap.values.firstOrNull { it.isNotBlank() }?.let { return it }
        for (alt in altTitles) {
            alt["id"]?.takeIf { it.isNotBlank() }?.let { return it }
            alt["en"]?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return "Tanpa Judul"
    }

    fun extractAltTitles(altTitles: List<Map<String, String>>, primaryTitle: String): List<String> {
        return altTitles
            .flatMap { it.values }
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.equals(primaryTitle, ignoreCase = true) }
            .distinct()
            .take(5)
    }

    fun extractDescription(descMap: Map<String, String>): String {
        val raw = descMap["id"]?.takeIf { it.isNotBlank() }
            ?: descMap["en"]?.takeIf { it.isNotBlank() }
            ?: descMap.values.firstOrNull { it.isNotBlank() }
            ?: "Sinopsis belum tersedia."
        return raw.replace(Regex("\\[.*?]\\(.*?\\)"), "").trim()
    }

    fun extractCoverUrl(mangaId: String, relationships: List<RelationshipDto>, sizeSuffix: String = ".512.jpg"): String? {
        val coverRel = relationships.firstOrNull { it.type == "cover_art" } ?: return null
        val fileName = coverRel.attributes?.get("fileName") as? String ?: return null
        return "https://uploads.mangadex.org/covers/$mangaId/$fileName$sizeSuffix"
    }

    fun toComicSummary(
        dto: MangaDataDto,
        stats: MangaStatisticsDto? = null,
        latestChapterInfo: LatestChapterInfo? = null
    ): ComicSummary {
        val attr = dto.attributes
        val title = extractTitle(attr.title, attr.altTitles)
        val genres = attr.tags
            .filter { it.attributes.group == "genre" || it.attributes.group == "theme" }
            .mapNotNull { it.attributes.name["id"] ?: it.attributes.name["en"] }
            .take(4)

        val latestCh = latestChapterInfo?.chapterNumber
            ?: attr.lastChapter?.takeIf { it.isNotBlank() }

        return ComicSummary(
            id = dto.id,
            title = title,
            coverUrl = extractCoverUrl(dto.id, dto.relationships, ".512.jpg"),
            status = ComicStatus.fromApi(attr.status),
            category = ComicCategory.fromOriginalLanguage(attr.originalLanguage),
            genres = genres,
            latestChapter = latestCh,
            contentRating = attr.contentRating,
            followsCount = stats?.follows,
            rating = stats?.rating?.bayesian ?: stats?.rating?.average,
            latestChapterInfo = latestChapterInfo
        )
    }

    fun toComicDetail(dto: MangaDataDto, stats: MangaStatisticsDto? = null): ComicDetail {
        val attr = dto.attributes
        val title = extractTitle(attr.title, attr.altTitles)
        val authors = dto.relationships
            .filter { it.type == "author" }
            .mapNotNull { it.attributes?.get("name") as? String }
            .distinct()
            .joinToString(", ")
            .ifBlank { "Tidak diketahui" }
        val artists = dto.relationships
            .filter { it.type == "artist" }
            .mapNotNull { it.attributes?.get("name") as? String }
            .distinct()
            .joinToString(", ")
            .ifBlank { authors }
        val genres = attr.tags
            .mapNotNull { it.attributes.name["id"] ?: it.attributes.name["en"] }
            .distinct()

        val ratingLabel = when (attr.contentRating?.lowercase()) {
            "safe" -> "Semua Umur (Safe)"
            "suggestive" -> "Remaja (Suggestive)"
            "erotica" -> "Dewasa (17+)"
            "pornographic" -> "Dewasa (18+)"
            else -> "Umum"
        }

        return ComicDetail(
            id = dto.id,
            title = title,
            altTitles = extractAltTitles(attr.altTitles, title),
            description = extractDescription(attr.description),
            coverUrl = extractCoverUrl(dto.id, dto.relationships, ".512.jpg"),
            author = authors,
            artist = artists,
            genres = genres,
            status = ComicStatus.fromApi(attr.status),
            category = ComicCategory.fromOriginalLanguage(attr.originalLanguage),
            contentRating = ratingLabel,
            year = attr.year,
            followsCount = stats?.follows,
            rating = stats?.rating?.bayesian ?: stats?.rating?.average
        )
    }

    fun isValidIndonesianChapterDto(dto: ChapterDataDto): Boolean {
        val attr = dto.attributes
        if (dto.id.isBlank()) return false
        if (!attr.translatedLanguage.equals("id", ignoreCase = true)) return false
        if (attr.isUnavailable == true) return false
        if (!attr.externalUrl.isNullOrBlank()) return false
        if (attr.pages <= 0) return false
        return true
    }

    fun toChapterItem(dto: ChapterDataDto): ChapterItem? {
        if (!isValidIndonesianChapterDto(dto)) return null
        val attr = dto.attributes
        val groupNames = dto.relationships
            .filter { it.type == "scanlation_group" }
            .mapNotNull { it.attributes?.get("name") as? String }
            .distinct()
            .joinToString(", ")
            .ifBlank { null }

        return ChapterItem(
            id = dto.id,
            chapterNumber = attr.chapter.orEmpty(),
            volume = attr.volume,
            title = attr.title?.takeIf { it.isNotBlank() },
            scanlationGroup = groupNames,
            publishedAt = DateFormatter.formatPublishedDate(attr.readableAt ?: attr.publishAt ?: attr.createdAt),
            pagesCount = attr.pages,
            externalUrl = attr.externalUrl
        )
    }

    fun toLatestChapterInfo(dto: ChapterDataDto): LatestChapterInfo? {
        if (!isValidIndonesianChapterDto(dto)) return null
        val attr = dto.attributes
        val groupNames = dto.relationships
            .filter { it.type == "scanlation_group" }
            .mapNotNull { it.attributes?.get("name") as? String }
            .distinct()
            .joinToString(", ")
            .ifBlank { null }

        return LatestChapterInfo(
            chapterId = dto.id,
            chapterNumber = attr.chapter?.takeIf { it.isNotBlank() } ?: "Oneshot",
            chapterTitle = attr.title?.takeIf { it.isNotBlank() },
            chapterLanguage = attr.translatedLanguage ?: "id",
            publishedAt = DateFormatter.formatPublishedDate(attr.readableAt ?: attr.publishAt ?: attr.createdAt),
            scanlationGroup = groupNames,
            pagesCount = attr.pages
        )
    }

    fun toChapterPages(
        chapterId: String,
        response: AtHomeServerResponse,
        quality: ImageQuality
    ): ChapterPages {
        val rawBase = response.baseUrl.trim().trimEnd('/')
        val baseUrl = when {
            rawBase.startsWith("https://", ignoreCase = true) -> rawBase
            rawBase.startsWith("http://", ignoreCase = true) -> "https://" + rawBase.removePrefix("http://")
            rawBase.isNotBlank() -> "https://$rawBase"
            else -> ""
        }
        val hash = response.chapter.hash
        val useDataSaver = quality == ImageQuality.DATA_SAVER && response.chapter.dataSaver.isNotEmpty()
        val files = if (useDataSaver) response.chapter.dataSaver else response.chapter.data
        val folder = if (useDataSaver) "data-saver" else "data"
        val urls = if (baseUrl.isBlank() || hash.isBlank()) {
            emptyList()
        } else {
            files.map { fileName -> "$baseUrl/$folder/$hash/$fileName" }
        }
        return ChapterPages(
            chapterId = chapterId,
            imageUrls = urls,
            quality = if (useDataSaver) ImageQuality.DATA_SAVER else ImageQuality.ORIGINAL
        )
    }

    fun toGenreTag(dto: TagDto): GenreTag? {
        val group = dto.attributes.group
        if (group != "genre" && group != "theme" && group != "format") return null
        val name = dto.attributes.name["id"] ?: dto.attributes.name["en"] ?: return null
        return GenreTag(id = dto.id, name = name)
    }
}
