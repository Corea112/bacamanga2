package com.bacamanga.data.remote.mangadex

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

interface MangaDexApiService {

    @GET("manga")
    suspend fun getMangaList(
        @Query("limit") limit: Int = 20,
        @Query("offset") offset: Int = 0,
        @Query("title") title: String? = null,
        @Query("availableTranslatedLanguage[]") availableTranslatedLanguage: List<String> = listOf("id"),
        @Query("originalLanguage[]") originalLanguages: List<String>? = null,
        @Query("status[]") statuses: List<String>? = null,
        @Query("includedTags[]") includedTags: List<String>? = null,
        @Query("ids[]") ids: List<String>? = null,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist"),
        @Query("contentRating[]") contentRatings: List<String> = listOf("safe", "suggestive"),
        @Query("hasAvailableChapters") hasAvailableChapters: String = "true",
        @QueryMap order: Map<String, String> = mapOf("order[followedCount]" to "desc")
    ): MangaListResponse

    @GET("manga")
    suspend fun getMangaByIds(
        @Query("ids[]") ids: List<String>,
        @Query("limit") limit: Int = 50,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist"),
        @Query("contentRating[]") contentRatings: List<String> = listOf("safe", "suggestive", "erotica", "pornographic")
    ): MangaListResponse

    @GET("manga/{id}")
    suspend fun getMangaDetail(
        @Path("id") mangaId: String,
        @Query("includes[]") includes: List<String> = listOf("cover_art", "author", "artist")
    ): MangaDetailResponse

    @GET("manga/{id}/feed")
    suspend fun getMangaFeed(
        @Path("id") mangaId: String,
        @Query("limit") limit: Int = 100,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") translatedLanguage: List<String> = listOf("id"),
        @Query("includes[]") includes: List<String> = listOf("scanlation_group"),
        @Query("contentRating[]") contentRatings: List<String> = listOf("safe", "suggestive", "erotica", "pornographic"),
        @Query("includeEmptyPages") includeEmptyPages: Int = 0,
        @QueryMap order: Map<String, String> = mapOf("order[chapter]" to "desc")
    ): ChapterListResponse

    @GET("chapter")
    suspend fun getLatestIndonesianChapters(
        @Query("limit") limit: Int = 30,
        @Query("offset") offset: Int = 0,
        @Query("translatedLanguage[]") translatedLanguage: List<String> = listOf("id"),
        @Query("includes[]") includes: List<String> = listOf("manga", "scanlation_group"),
        @Query("contentRating[]") contentRatings: List<String> = listOf("safe", "suggestive"),
        @Query("includeEmptyPages") includeEmptyPages: Int = 0,
        @QueryMap order: Map<String, String> = mapOf("order[readableAt]" to "desc")
    ): ChapterListResponse

    @GET("chapter/{id}")
    suspend fun getChapterDetail(
        @Path("id") chapterId: String,
        @Query("includes[]") includes: List<String> = listOf("scanlation_group", "manga")
    ): ChapterDetailResponse

    @GET("at-home/server/{chapterId}")
    suspend fun getAtHomeServer(
        @Path("chapterId") chapterId: String
    ): AtHomeServerResponse

    @GET("manga/tag")
    suspend fun getMangaTags(): TagListResponse

    @GET("statistics/manga")
    suspend fun getMangaStatistics(
        @Query("manga[]") mangaIds: List<String>
    ): StatisticsResponse
}
