package com.bacamanga.data.repository

import android.util.Log
import com.bacamanga.core.AppResult
import com.bacamanga.core.NetworkConnectivity
import com.bacamanga.core.NetworkErrorMapper
import com.bacamanga.data.remote.mangadex.MangaDataDto
import com.bacamanga.data.remote.mangadex.MangaDexApiService
import com.bacamanga.data.remote.mangadex.MangaDexMapper
import com.bacamanga.data.remote.mangadex.MangaDexRequestExecutor
import com.bacamanga.data.remote.mangadex.MangaStatisticsDto
import com.bacamanga.domain.ContinueReadingResolver
import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ChapterPages
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicDetail
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.ComicSummary
import com.bacamanga.domain.model.GenreTag
import com.bacamanga.domain.model.ImageQuality
import com.bacamanga.domain.model.LatestChapterInfo
import com.bacamanga.domain.model.SortOption
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "BacaMangaRepo"

data class PagedComicsResult(
    val items: List<ComicSummary>,
    val total: Int,
    val hasMore: Boolean,
    val nextOffset: Int = 0
)

data class MangaDetailBundle(
    val detail: ComicDetail,
    val chapters: List<ChapterItem>
)

private data class TimedCacheEntry<T>(
    val value: T,
    val cachedAtMs: Long = System.currentTimeMillis()
) {
    fun isFresh(ttlMs: Long): Boolean = System.currentTimeMillis() - cachedAtMs < ttlMs
}

private sealed interface VerifiedIdChapterState {
    data class Available(val latestChapter: LatestChapterInfo) : VerifiedIdChapterState
    data object Unavailable : VerifiedIdChapterState
}

class MangaRepository(
    private val api: MangaDexApiService,
    private val requestExecutor: MangaDexRequestExecutor,
    private val networkConnectivity: NetworkConnectivity
) {
    // Primary entity & relation caches
    private val mangaDtoCache = ConcurrentHashMap<String, TimedCacheEntry<MangaDataDto>>()
    private val mangaStatsCache = ConcurrentHashMap<String, TimedCacheEntry<MangaStatisticsDto>>()
    private val mangaDetailCache = ConcurrentHashMap<String, TimedCacheEntry<ComicDetail>>()
    private val chaptersCache = ConcurrentHashMap<String, TimedCacheEntry<List<ChapterItem>>>()
    private val latestChapterByMangaCache = ConcurrentHashMap<String, LatestChapterInfo>()
    private val verifiedIdChapterCache = ConcurrentHashMap<String, TimedCacheEntry<VerifiedIdChapterState>>()
    private val chapterDetailCache = ConcurrentHashMap<String, ChapterItem>()
    private val atHomePagesCache = ConcurrentHashMap<String, TimedCacheEntry<ChapterPages>>()

    // Catalog caches (eliminates redundant API calls when switching screens/tabs)
    private val pagedCatalogCache = ConcurrentHashMap<String, TimedCacheEntry<PagedComicsResult>>()
    private var genresCache: List<GenreTag>? = null

    // In-flight deduplication to avoid duplicate parallel requests for the exact same key
    private val inFlightPagedJobs = ConcurrentHashMap<String, Deferred<AppResult<PagedComicsResult>>>()
    private val inFlightChapterJobs = ConcurrentHashMap<String, Deferred<AppResult<List<ChapterItem>>>>()
    private val inFlightDetailJobs = ConcurrentHashMap<String, Deferred<AppResult<MangaDetailBundle>>>()

    fun clearCatalogCache() {
        pagedCatalogCache.clear()
        chaptersCache.clear()
        mangaDetailCache.clear()
        atHomePagesCache.clear()
    }

    suspend fun getPopularComics(
        limit: Int = 14,
        offset: Int = 0,
        forceRefresh: Boolean = false
    ): AppResult<PagedComicsResult> = deduplicatedPagedCall("popular:$limit:$offset", forceRefresh) {
        val cacheKey = "popular:$limit:$offset"
        val cached = pagedCatalogCache[cacheKey]

        try {
            // Small buffer (+2) avoids over-fetching and minimizes /feed verification load
            val fetchLimit = (limit + 2).coerceAtMost(20)
            val response = requestExecutor.execute("GET /manga (popular offset=$offset)") {
                api.getMangaList(
                    limit = fetchLimit,
                    offset = offset,
                    availableTranslatedLanguage = listOf("id"),
                    order = mapOf("order[followedCount]" to "desc")
                )
            }
            val verified = verifyAndBuildSummaries(response.data, targetLimit = limit)
            val result = PagedComicsResult(
                items = verified,
                total = response.total,
                hasMore = offset + response.data.size < response.total,
                nextOffset = offset + response.data.size
            )
            if (verified.isNotEmpty()) {
                pagedCatalogCache[cacheKey] = TimedCacheEntry(result)
            }
            AppResult.Success(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "getPopularComics error: ${e.message}", e)
            // Fallback cleanly to stale valid cache on temporary connection drop
            if (!forceRefresh && cached != null && cached.value.items.isNotEmpty()) {
                Log.w(TAG, "Returning cached popular comics after network error")
                return@deduplicatedPagedCall AppResult.Success(cached.value)
            }
            NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
        }
    }

    /**
     * Fetches Latest Updates directly via paginated GET /chapter?translatedLanguage[]=id&order[readableAt]=desc
     * using cached manga metadata where available to avoid N+1 chapter/detail bursts.
     */
    suspend fun getLatestUpdatedChaptersPaged(
        limit: Int = 32,
        offset: Int = 0,
        category: ComicCategory = ComicCategory.SEMUA,
        status: ComicStatus? = null,
        genreIds: List<String> = emptyList(),
        query: String = "",
        forceRefresh: Boolean = false
    ): AppResult<PagedComicsResult> {
        val cacheKey = "latest:$limit:$offset:${category.name}:${status?.name}:${genreIds.sorted().joinToString(",")}:${query.trim().lowercase()}"
        return deduplicatedPagedCall(cacheKey, forceRefresh) {
            val cached = pagedCatalogCache[cacheKey]
            try {
                // Single paginated GET /chapter request (warms verified ID cache in 1 HTTP call)
                val chaptersResponse = requestExecutor.execute("GET /chapter (latest id offset=$offset)") {
                    api.getLatestIndonesianChapters(
                        limit = limit.coerceIn(15, 60),
                        offset = offset,
                        translatedLanguage = listOf("id"),
                        includes = listOf("manga", "scanlation_group")
                    )
                }
                val totalFromApi = chaptersResponse.total
                val nextOffset = offset + chaptersResponse.data.size

                val collectedByManga = linkedMapOf<String, LatestChapterInfo>()
                for (ch in chaptersResponse.data) {
                    val mangaId = ch.relationships.firstOrNull { it.type == "manga" }?.id.orEmpty()
                    if (mangaId.isBlank()) continue
                    val info = MangaDexMapper.toLatestChapterInfo(ch) ?: continue
                    MangaDexMapper.toChapterItem(ch)?.let { chapterDetailCache[it.id] = it }

                    if (!latestChapterByMangaCache.containsKey(mangaId)) {
                        latestChapterByMangaCache[mangaId] = info
                    }
                    verifiedIdChapterCache[mangaId] = TimedCacheEntry(VerifiedIdChapterState.Available(info))
                    if (!collectedByManga.containsKey(mangaId)) {
                        collectedByManga[mangaId] = info
                    }
                }

                if (collectedByManga.isEmpty()) {
                    val emptyResult = PagedComicsResult(
                        items = emptyList(),
                        total = totalFromApi,
                        hasMore = nextOffset < totalFromApi,
                        nextOffset = nextOffset
                    )
                    return@deduplicatedPagedCall AppResult.Success(emptyResult)
                }

                val allMangaIds = collectedByManga.keys.toList()
                // Only request uncached manga DTOs (covers + tags) in one batched call
                val uncachedIds = allMangaIds.filter { mangaDtoCache[it]?.isFresh(DETAIL_TTL_MS) != true }
                if (uncachedIds.isNotEmpty()) {
                    uncachedIds.chunked(40).forEach { chunk ->
                        val batchResp = requestExecutor.execute("GET /manga (batch=${chunk.size})") {
                            api.getMangaByIds(ids = chunk, limit = chunk.size)
                        }
                        batchResp.data.forEach { dto ->
                            mangaDtoCache[dto.id] = TimedCacheEntry(dto)
                        }
                    }
                }

                val stats = fetchStatsSafely(allMangaIds)
                val normalizedQuery = query.trim().lowercase()

                val items = allMangaIds.mapNotNull { mangaId ->
                    val dto = mangaDtoCache[mangaId]?.value ?: return@mapNotNull null
                    val latestInfo = collectedByManga[mangaId] ?: return@mapNotNull null
                    val summary = MangaDexMapper.toComicSummary(
                        dto = dto,
                        stats = stats[mangaId],
                        latestChapterInfo = latestInfo
                    )

                    if (!summary.hasValidIndonesianChapter) return@mapNotNull null
                    if (category != ComicCategory.SEMUA && summary.category != category) return@mapNotNull null
                    if (status != null && summary.status != status) return@mapNotNull null
                    if (genreIds.isNotEmpty()) {
                        val mangaTagIds = dto.attributes.tags.map { it.id }.toSet()
                        if (!genreIds.all { it in mangaTagIds }) return@mapNotNull null
                    }
                    if (normalizedQuery.isNotBlank() && !summary.title.lowercase().contains(normalizedQuery)) {
                        return@mapNotNull null
                    }
                    summary
                }

                val result = PagedComicsResult(
                    items = items,
                    total = totalFromApi,
                    hasMore = nextOffset < totalFromApi,
                    nextOffset = nextOffset
                )
                if (items.isNotEmpty()) {
                    pagedCatalogCache[cacheKey] = TimedCacheEntry(result)
                }
                AppResult.Success(result)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "getLatestUpdatedChaptersPaged error: ${e.message}", e)
                if (!forceRefresh && cached != null && cached.value.items.isNotEmpty()) {
                    Log.w(TAG, "Returning cached latest updates after network error")
                    return@deduplicatedPagedCall AppResult.Success(cached.value)
                }
                NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
            }
        }
    }

    suspend fun getLatestUpdatedComics(
        limit: Int = 14,
        forceRefresh: Boolean = false
    ): AppResult<List<ComicSummary>> =
        when (val res = getLatestUpdatedChaptersPaged(limit = 50, offset = 0, forceRefresh = forceRefresh)) {
            is AppResult.Success -> AppResult.Success(res.data.items.take(limit))
            is AppResult.Error -> res
            AppResult.Loading -> AppResult.Loading
        }

    suspend fun getComicsByCategory(
        category: ComicCategory,
        limit: Int = 12,
        offset: Int = 0,
        forceRefresh: Boolean = false
    ): AppResult<PagedComicsResult> = deduplicatedPagedCall("cat:${category.name}:$limit:$offset", forceRefresh) {
        val cacheKey = "cat:${category.name}:$limit:$offset"
        val cached = pagedCatalogCache[cacheKey]

        try {
            val langFilter = category.languageCodes.takeIf { it.isNotEmpty() }
            val fetchLimit = (limit + 2).coerceAtMost(20)
            val response = requestExecutor.execute("GET /manga (category=${category.name})") {
                api.getMangaList(
                    limit = fetchLimit,
                    offset = offset,
                    availableTranslatedLanguage = listOf("id"),
                    originalLanguages = langFilter,
                    order = mapOf("order[followedCount]" to "desc")
                )
            }
            val verified = verifyAndBuildSummaries(
                dtos = response.data.filter { category == ComicCategory.SEMUA || ComicCategory.fromOriginalLanguage(it.attributes.originalLanguage) == category },
                targetLimit = limit
            )
            val result = PagedComicsResult(
                items = verified,
                total = response.total,
                hasMore = offset + response.data.size < response.total,
                nextOffset = offset + response.data.size
            )
            if (verified.isNotEmpty()) {
                pagedCatalogCache[cacheKey] = TimedCacheEntry(result)
            }
            AppResult.Success(result)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "getComicsByCategory error: ${e.message}", e)
            if (!forceRefresh && cached != null && cached.value.items.isNotEmpty()) {
                return@deduplicatedPagedCall AppResult.Success(cached.value)
            }
            NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
        }
    }

    suspend fun searchComics(
        query: String,
        category: ComicCategory,
        status: ComicStatus?,
        genreIds: List<String>,
        sortOption: SortOption,
        limit: Int = 16,
        offset: Int = 0,
        forceRefresh: Boolean = false
    ): AppResult<PagedComicsResult> = withContext(Dispatchers.IO) {
        if (sortOption == SortOption.LATEST && query.isBlank()) {
            return@withContext getLatestUpdatedChaptersPaged(
                limit = 32,
                offset = offset,
                category = category,
                status = status,
                genreIds = genreIds,
                query = query,
                forceRefresh = forceRefresh
            )
        }

        val cacheKey = "search:${query.trim().lowercase()}:${category.name}:${status?.name}:${genreIds.sorted().joinToString(",")}:${sortOption.name}:$limit:$offset"
        deduplicatedPagedCall(cacheKey, forceRefresh) {
            val cached = pagedCatalogCache[cacheKey]
            try {
                val orderMap = when {
                    query.isNotBlank() && sortOption == SortOption.POPULAR ->
                        mapOf("order[relevance]" to "desc")
                    else -> mapOf("order[${sortOption.orderKey}]" to sortOption.orderDirection)
                }

                // Paginated single query fetch + bounded chunked verification
                val response = requestExecutor.execute("GET /manga (search offset=$offset)") {
                    api.getMangaList(
                        limit = limit,
                        offset = offset,
                        title = query.trim().takeIf { it.isNotBlank() },
                        availableTranslatedLanguage = listOf("id"),
                        originalLanguages = category.languageCodes.takeIf { it.isNotEmpty() },
                        statuses = status?.apiValue?.takeIf { it.isNotBlank() }?.let { listOf(it) },
                        includedTags = genreIds.takeIf { it.isNotEmpty() },
                        order = orderMap
                    )
                }
                val filteredDtos = response.data.filter {
                    category == ComicCategory.SEMUA ||
                        ComicCategory.fromOriginalLanguage(it.attributes.originalLanguage) == category
                }
                val verified = verifyAndBuildSummaries(filteredDtos, targetLimit = limit)
                val nextOffset = offset + response.data.size
                val result = PagedComicsResult(
                    items = verified.distinctBy { it.id },
                    total = response.total,
                    hasMore = response.data.isNotEmpty() && nextOffset < response.total,
                    nextOffset = nextOffset
                )
                if (result.items.isNotEmpty()) {
                    pagedCatalogCache[cacheKey] = TimedCacheEntry(result)
                }
                AppResult.Success(result)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "searchComics error: ${e.message}", e)
                if (!forceRefresh && cached != null && cached.value.items.isNotEmpty()) {
                    return@deduplicatedPagedCall AppResult.Success(cached.value)
                }
                NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
            }
        }
    }

    /**
     * Checks catalog items for readable Indonesian chapters with:
     * - Cache-first lookup (from GET /chapter & prior verifications = 0 HTTP calls)
     * - Max 3 concurrent requests via Semaphore(3)
     * - Early stop once [targetLimit] verified comics are found so extra cards never spawn wasted requests
     */
    private suspend fun verifyAndBuildSummaries(
        dtos: List<MangaDataDto>,
        targetLimit: Int
    ): List<ComicSummary> = coroutineScope {
        val candidateDtos = dtos.filter { dto ->
            dto.id.isNotBlank() &&
                dto.attributes.availableTranslatedLanguages.any { it.equals("id", ignoreCase = true) }
        }
        if (candidateDtos.isEmpty()) return@coroutineScope emptyList()

        candidateDtos.forEach { mangaDtoCache[it.id] = TimedCacheEntry(it) }

        val verifiedPairs = linkedMapOf<String, VerifiedIdChapterState.Available>()
        val uncachedCandidates = mutableListOf<MangaDataDto>()

        for (dto in candidateDtos) {
            val cachedVerify = verifiedIdChapterCache[dto.id]
            if (cachedVerify != null && cachedVerify.isFresh(VERIFIED_TTL_MS)) {
                val v = cachedVerify.value
                if (v is VerifiedIdChapterState.Available) {
                    verifiedPairs[dto.id] = v
                }
                continue
            }
            val fromLatest = latestChapterByMangaCache[dto.id]
            if (fromLatest != null) {
                val avail = VerifiedIdChapterState.Available(fromLatest)
                verifiedIdChapterCache[dto.id] = TimedCacheEntry(avail)
                verifiedPairs[dto.id] = avail
                continue
            }
            uncachedCandidates.add(dto)
        }

        // Verify uncached manga in small chunks of 3 with fail-fast (0 retries per card)
        // and bounded 12s budget so catalog screens never hang on individual /feed checks.
        if (verifiedPairs.size < targetLimit && uncachedCandidates.isNotEmpty()) {
            val semaphore = Semaphore(3)
            withTimeoutOrNull(12_000L) {
                for (batch in uncachedCandidates.chunked(3)) {
                    if (verifiedPairs.size >= targetLimit) break
                    val batchResults = batch.map { dto ->
                        async {
                            semaphore.withPermit {
                                val mangaId = dto.id
                                val verifiedState = try {
                                    val feed = requestExecutor.execute(
                                        operationName = "GET /manga/$mangaId/feed (verify)",
                                        maxRetriesOverride = 0
                                    ) {
                                        api.getMangaFeed(
                                            mangaId = mangaId,
                                            limit = 3,
                                            offset = 0,
                                            translatedLanguage = listOf("id"),
                                            order = mapOf("order[chapter]" to "desc")
                                        )
                                    }
                                    val validInfo = feed.data
                                        .firstNotNullOfOrNull { MangaDexMapper.toLatestChapterInfo(it) }
                                    if (validInfo != null) {
                                        latestChapterByMangaCache[mangaId] = validInfo
                                        feed.data.forEach { chDto ->
                                            MangaDexMapper.toChapterItem(chDto)?.let { chapterDetailCache[it.id] = it }
                                        }
                                        VerifiedIdChapterState.Available(validInfo)
                                    } else {
                                        VerifiedIdChapterState.Unavailable
                                    }
                                } catch (ce: CancellationException) {
                                    throw ce
                                } catch (e: Exception) {
                                    Log.w(TAG, "Verification skipped for mangaId=$mangaId: ${e.message}")
                                    null
                                }
                                if (verifiedState != null) {
                                    verifiedIdChapterCache[mangaId] = TimedCacheEntry(verifiedState)
                                }
                                mangaId to verifiedState
                            }
                        }
                    }.awaitAll()

                    for ((mangaId, state) in batchResults) {
                        if (state is VerifiedIdChapterState.Available) {
                            verifiedPairs[mangaId] = state
                        }
                    }
                }
            }
        }

        val orderedValidDtos = candidateDtos
            .filter { verifiedPairs.containsKey(it.id) }
            .take(targetLimit)
        val stats = fetchStatsSafely(orderedValidDtos.map { it.id })

        orderedValidDtos.mapNotNull { dto ->
            val state = verifiedPairs[dto.id] ?: return@mapNotNull null
            val summary = MangaDexMapper.toComicSummary(
                dto = dto,
                stats = stats[dto.id],
                latestChapterInfo = state.latestChapter
            )
            if (summary.hasValidIndonesianChapter) summary else null
        }
    }

    suspend fun getGenres(): AppResult<List<GenreTag>> = withContext(Dispatchers.IO) {
        genresCache?.let { return@withContext AppResult.Success(it) }
        try {
            val response = requestExecutor.execute("GET /manga/tag") {
                api.getMangaTags()
            }
            val tags = response.data
                .mapNotNull { MangaDexMapper.toGenreTag(it) }
                .sortedBy { it.name }
            if (tags.isNotEmpty()) {
                genresCache = tags
            }
            AppResult.Success(tags)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            genresCache?.let { return@withContext AppResult.Success(it) }
            NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
        }
    }

    suspend fun getMangaDetailAndChapters(
        mangaId: String,
        sortAscending: Boolean = false,
        forceRefresh: Boolean = false
    ): AppResult<MangaDetailBundle> = withContext(Dispatchers.IO) {
        val jobKey = "bundle:$mangaId:$sortAscending"
        val existingJob = inFlightDetailJobs[jobKey]
        if (!forceRefresh && existingJob != null && existingJob.isActive) {
            return@withContext existingJob.await()
        }

        val cachedDetail = mangaDetailCache[mangaId]
        val cachedChapters = chaptersCache["$mangaId:$sortAscending"]
        if (!forceRefresh &&
            cachedDetail != null && cachedDetail.isFresh(DETAIL_TTL_MS) &&
            cachedChapters != null && cachedChapters.isFresh(CHAPTERS_TTL_MS)
        ) {
            return@withContext AppResult.Success(
                MangaDetailBundle(detail = cachedDetail.value, chapters = cachedChapters.value)
            )
        }

        val deferred = async {
            try {
                val chaptersKey = "$mangaId:$sortAscending"
                val dtoDeferred = async {
                    if (!forceRefresh && mangaDtoCache[mangaId]?.isFresh(DETAIL_TTL_MS) == true) {
                        mangaDtoCache[mangaId]!!.value
                    } else {
                        requestExecutor.execute("GET /manga/$mangaId") {
                            api.getMangaDetail(mangaId).data
                        }.also { mangaDtoCache[mangaId] = TimedCacheEntry(it) }
                    }
                }
                val statsDeferred = async { fetchStatsSafely(listOf(mangaId)) }
                val chaptersDeferred = async {
                    if (!forceRefresh && chaptersCache[chaptersKey]?.isFresh(CHAPTERS_TTL_MS) == true) {
                        chaptersCache[chaptersKey]!!.value
                    } else {
                        fetchAllIndonesianChapters(mangaId, sortAscending).also { list ->
                            chaptersCache[chaptersKey] = TimedCacheEntry(list)
                            chaptersCache["$mangaId:${!sortAscending}"] = TimedCacheEntry(list.reversed())
                        }
                    }
                }

                val dto = dtoDeferred.await()
                val stats = statsDeferred.await()
                val detail = MangaDexMapper.toComicDetail(dto, stats[mangaId]).also {
                    mangaDetailCache[mangaId] = TimedCacheEntry(it)
                }
                val chapters = chaptersDeferred.await()
                AppResult.Success(MangaDetailBundle(detail = detail, chapters = chapters))
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "getMangaDetailAndChapters error for mangaId=$mangaId: ${e.message}", e)
                if (!forceRefresh && cachedDetail != null && cachedChapters != null) {
                    Log.w(TAG, "Returning cached detail & chapters for $mangaId after network error")
                    return@async AppResult.Success(
                        MangaDetailBundle(detail = cachedDetail.value, chapters = cachedChapters.value)
                    )
                }
                NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
            } finally {
                inFlightDetailJobs.remove(jobKey)
            }
        }
        inFlightDetailJobs[jobKey] = deferred
        deferred.await()
    }

    suspend fun getIndonesianChaptersOnly(
        mangaId: String,
        sortAscending: Boolean = false,
        forceRefresh: Boolean = false
    ): AppResult<List<ChapterItem>> = withContext(Dispatchers.IO) {
        val cacheKey = "$mangaId:$sortAscending"
        val cached = chaptersCache[cacheKey]
        if (!forceRefresh && cached != null && cached.isFresh(CHAPTERS_TTL_MS)) {
            return@withContext AppResult.Success(cached.value)
        }

        val existingJob = inFlightChapterJobs[cacheKey]
        if (!forceRefresh && existingJob != null && existingJob.isActive) {
            return@withContext existingJob.await()
        }

        val deferred = async {
            try {
                val chapters = fetchAllIndonesianChapters(mangaId, sortAscending)
                chaptersCache[cacheKey] = TimedCacheEntry(chapters)
                chaptersCache["$mangaId:${!sortAscending}"] = TimedCacheEntry(chapters.reversed())
                AppResult.Success(chapters)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Log.e(TAG, "getIndonesianChaptersOnly error for mangaId=$mangaId: ${e.message}", e)
                if (!forceRefresh && cached != null) {
                    return@async AppResult.Success(cached.value)
                }
                NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
            } finally {
                inFlightChapterJobs.remove(cacheKey)
            }
        }
        inFlightChapterJobs[cacheKey] = deferred
        deferred.await()
    }

    suspend fun getChapterInfo(chapterId: String): ChapterItem? = withContext(Dispatchers.IO) {
        chapterDetailCache[chapterId]?.let { return@withContext it }
        try {
            val resp = requestExecutor.execute("GET /chapter/$chapterId") {
                api.getChapterDetail(chapterId)
            }
            val mapped = MangaDexMapper.toChapterItem(resp.data)
            if (mapped != null) {
                chapterDetailCache[chapterId] = mapped
            }
            mapped
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "getChapterInfo error for chapterId=$chapterId: ${e.message}", e)
            null
        }
    }

    private suspend fun fetchAllIndonesianChapters(
        mangaId: String,
        sortAscending: Boolean
    ): List<ChapterItem> {
        val direction = if (sortAscending) "asc" else "desc"
        val collected = mutableListOf<ChapterItem>()
        var offset = 0
        val pageSize = 100
        var total = Int.MAX_VALUE

        while (offset < total && offset < 500) {
            val feed = requestExecutor.execute("GET /manga/$mangaId/feed (offset=$offset)") {
                api.getMangaFeed(
                    mangaId = mangaId,
                    limit = pageSize,
                    offset = offset,
                    translatedLanguage = listOf("id"),
                    order = mapOf(
                        "order[volume]" to direction,
                        "order[chapter]" to direction
                    )
                )
            }
            total = feed.total
            val mapped = feed.data.mapNotNull { dto ->
                MangaDexMapper.toChapterItem(dto)?.also { item ->
                    chapterDetailCache[item.id] = item
                }
            }
            collected.addAll(mapped)
            if (feed.data.isEmpty()) break
            offset += feed.data.size
        }
        val orderedAscending = ContinueReadingResolver.sortChaptersAscending(collected)
        return if (sortAscending) orderedAscending else orderedAscending.reversed()
    }

    suspend fun getChapterPages(
        chapterId: String,
        quality: ImageQuality
    ): AppResult<ChapterPages> = withContext(Dispatchers.IO) {
        val cacheKey = "$chapterId:${quality.name}"
        val cached = atHomePagesCache[cacheKey]
        if (cached != null && cached.isFresh(AT_HOME_TTL_MS)) {
            Log.d(TAG, "getChapterPages cache HIT for chapterId=$chapterId (${quality.name})")
            return@withContext AppResult.Success(cached.value)
        }

        try {
            val atHome = requestExecutor.execute("GET /at-home/server/$chapterId") {
                api.getAtHomeServer(chapterId)
            }
            val pages = MangaDexMapper.toChapterPages(chapterId, atHome, quality)
            if (pages.imageUrls.isEmpty()) {
                Log.w(TAG, "getChapterPages empty images for chapterId=$chapterId")
                AppResult.Error("Halaman chapter tidak tersedia atau merupakan tautan eksternal.")
            } else {
                atHomePagesCache[cacheKey] = TimedCacheEntry(pages)
                AppResult.Success(pages)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "getChapterPages error for chapterId=$chapterId: ${e.message}", e)
            NetworkErrorMapper.toIndonesianMessage(e, networkConnectivity.isInternetAvailable())
        }
    }

    private suspend fun deduplicatedPagedCall(
        key: String,
        forceRefresh: Boolean,
        block: suspend () -> AppResult<PagedComicsResult>
    ): AppResult<PagedComicsResult> = withContext(Dispatchers.IO) {
        val cached = pagedCatalogCache[key]
        if (!forceRefresh && cached != null && cached.isFresh(CATALOG_TTL_MS)) {
            return@withContext AppResult.Success(cached.value)
        }
        val existing = inFlightPagedJobs[key]
        if (!forceRefresh && existing != null && existing.isActive) {
            return@withContext existing.await()
        }
        val deferred = async {
            try {
                block()
            } finally {
                inFlightPagedJobs.remove(key)
            }
        }
        inFlightPagedJobs[key] = deferred
        deferred.await()
    }

    private suspend fun fetchStatsSafely(mangaIds: List<String>): Map<String, MangaStatisticsDto> {
        if (mangaIds.isEmpty()) return emptyMap()
        val uncached = mangaIds.filter { mangaStatsCache[it]?.isFresh(DETAIL_TTL_MS) != true }
        if (uncached.isNotEmpty()) {
            try {
                withTimeoutOrNull(4_000L) {
                    val resp = api.getMangaStatistics(uncached.take(40)).statistics
                    resp.forEach { (id, dto) ->
                        mangaStatsCache[id] = TimedCacheEntry(dto)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Keep partial cached stats silently
            }
        }
        return mangaIds.mapNotNull { id -> mangaStatsCache[id]?.value?.let { id to it } }.toMap()
    }

    companion object {
        private const val CATALOG_TTL_MS = 5 * 60 * 1000L
        private const val DETAIL_TTL_MS = 10 * 60 * 1000L
        private const val CHAPTERS_TTL_MS = 10 * 60 * 1000L
        private const val AT_HOME_TTL_MS = 10 * 60 * 1000L
        private const val VERIFIED_TTL_MS = 30 * 60 * 1000L
    }
}
