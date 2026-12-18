package com.bacamanga.data.remote.mangadex

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class MangaListResponse(
    val result: String,
    val data: List<MangaDataDto> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0
)

@JsonClass(generateAdapter = true)
data class MangaDetailResponse(
    val result: String,
    val data: MangaDataDto
)

@JsonClass(generateAdapter = true)
data class MangaDataDto(
    val id: String,
    val type: String,
    val attributes: MangaAttributesDto,
    val relationships: List<RelationshipDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class MangaAttributesDto(
    val title: Map<String, String> = emptyMap(),
    val altTitles: List<Map<String, String>> = emptyList(),
    val description: Map<String, String> = emptyMap(),
    val originalLanguage: String? = null,
    val lastVolume: String? = null,
    val lastChapter: String? = null,
    val status: String? = null,
    val year: Int? = null,
    val contentRating: String? = null,
    val tags: List<TagDto> = emptyList(),
    val availableTranslatedLanguages: List<String> = emptyList(),
    val latestUploadedChapter: String? = null
)

@JsonClass(generateAdapter = true)
data class TagDto(
    val id: String,
    val type: String,
    val attributes: TagAttributesDto
)

@JsonClass(generateAdapter = true)
data class TagAttributesDto(
    val name: Map<String, String> = emptyMap(),
    val group: String? = null
)

@JsonClass(generateAdapter = true)
data class TagListResponse(
    val result: String,
    val data: List<TagDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class RelationshipDto(
    val id: String,
    val type: String,
    val attributes: Map<String, Any?>? = null
)

@JsonClass(generateAdapter = true)
data class ChapterListResponse(
    val result: String,
    val data: List<ChapterDataDto> = emptyList(),
    val limit: Int = 0,
    val offset: Int = 0,
    val total: Int = 0
)

@JsonClass(generateAdapter = true)
data class ChapterDetailResponse(
    val result: String,
    val data: ChapterDataDto
)

@JsonClass(generateAdapter = true)
data class ChapterDataDto(
    val id: String,
    val type: String,
    val attributes: ChapterAttributesDto,
    val relationships: List<RelationshipDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class ChapterAttributesDto(
    val volume: String? = null,
    val chapter: String? = null,
    val title: String? = null,
    val translatedLanguage: String? = null,
    val externalUrl: String? = null,
    val isUnavailable: Boolean? = null,
    val publishAt: String? = null,
    val readableAt: String? = null,
    val createdAt: String? = null,
    val pages: Int = 0
)

@JsonClass(generateAdapter = true)
data class AtHomeServerResponse(
    val result: String,
    val baseUrl: String,
    val chapter: AtHomeChapterDto
)

@JsonClass(generateAdapter = true)
data class AtHomeChapterDto(
    val hash: String,
    val data: List<String> = emptyList(),
    val dataSaver: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class StatisticsResponse(
    val result: String,
    val statistics: Map<String, MangaStatisticsDto> = emptyMap()
)

@JsonClass(generateAdapter = true)
data class MangaStatisticsDto(
    val rating: RatingDto? = null,
    val follows: Int? = null
)

@JsonClass(generateAdapter = true)
data class RatingDto(
    val average: Double? = null,
    val bayesian: Double? = null
)
