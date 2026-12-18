package com.bacamanga.data.repository

import com.bacamanga.data.local.CollectionDao
import com.bacamanga.data.local.FavoriteComicEntity
import com.bacamanga.data.local.ReadingProgressEntity
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicDetail
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.FavoriteComic
import com.bacamanga.domain.model.ReadingProgress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class CollectionRepository(
    private val dao: CollectionDao
) {
    // Dedicated IO scope so exit/onCleared progress flushes are never cancelled when a ViewModel exits
    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeFavorites(userId: String): Flow<List<FavoriteComic>> {
        val uid = userId.ifBlank { GUEST_USER_ID }
        return dao.observeFavorites(uid).map { list ->
            list.map {
                FavoriteComic(
                    mangaId = it.mangaId,
                    userId = it.userId,
                    title = it.title,
                    coverUrl = it.coverUrl,
                    category = safeCategory(it.categoryName),
                    status = safeStatus(it.statusName),
                    latestChapter = it.latestChapter,
                    addedAt = it.addedAt
                )
            }
        }
    }

    fun observeIsFavorite(userId: String, mangaId: String): Flow<Boolean> {
        val uid = userId.ifBlank { GUEST_USER_ID }
        return dao.observeIsFavorite(uid, mangaId)
    }

    fun observeLatestProgressPerManga(userId: String): Flow<List<ReadingProgress>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return dao.observeLatestProgressPerManga(userId).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeAllHistoryForUser(userId: String): Flow<List<ReadingProgress>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return dao.observeAllHistoryForUser(userId).map { list ->
            list.map { it.toDomain() }
        }
    }

    fun observeProgressMapForManga(userId: String, mangaId: String): Flow<Map<String, ReadingProgress>> {
        if (userId.isBlank()) return flowOf(emptyMap())
        return dao.observeProgressForManga(userId, mangaId).map { list ->
            list.associate { it.chapterId to it.toDomain() }
        }
    }

    fun observeLatestProgressForManga(userId: String, mangaId: String): Flow<ReadingProgress?> {
        if (userId.isBlank()) return flowOf(null)
        return dao.observeProgressForManga(userId, mangaId).map { list ->
            list.firstOrNull()?.toDomain()
        }
    }

    suspend fun getLatestProgressForManga(userId: String, mangaId: String): ReadingProgress? {
        if (userId.isBlank()) return null
        return dao.getLatestProgressForManga(userId, mangaId)?.toDomain()
    }

    suspend fun toggleFavorite(
        userId: String,
        detail: ComicDetail,
        latestChapter: String?,
        currentlyFavorite: Boolean
    ) {
        val uid = userId.ifBlank { GUEST_USER_ID }
        if (currentlyFavorite) {
            dao.removeFavorite(uid, detail.id)
        } else {
            dao.insertFavorite(
                FavoriteComicEntity(
                    userId = uid,
                    mangaId = detail.id,
                    title = detail.title,
                    coverUrl = detail.coverUrl,
                    categoryName = detail.category.name,
                    statusName = detail.status.name,
                    latestChapter = latestChapter,
                    addedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun removeFavorite(userId: String, mangaId: String) {
        val uid = userId.ifBlank { GUEST_USER_ID }
        dao.removeFavorite(uid, mangaId)
    }

    suspend fun saveReadingProgress(
        userId: String,
        mangaId: String,
        mangaTitle: String,
        coverUrl: String?,
        category: ComicCategory,
        status: ComicStatus,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String?,
        scanlationGroup: String?,
        lastReadPage: Int,
        totalPages: Int
    ) {
        if (userId.isBlank() || mangaId.isBlank() || chapterId.isBlank()) return
        val safeTotal = totalPages.coerceAtLeast(1)
        val clampedPage = lastReadPage.coerceIn(0, safeTotal - 1)
        val reachedLastPage = totalPages > 0 && clampedPage >= safeTotal - 1
        val existing = dao.getProgressForChapter(userId, chapterId)
        val isCompleted = (existing?.isCompleted == true) || reachedLastPage
        val pct = if (isCompleted) {
            100f
        } else {
            (((clampedPage + 1).toFloat() / safeTotal.toFloat()) * 100f).coerceIn(0f, 100f)
        }
        val now = System.currentTimeMillis()

        val updatedRows = dao.updateExistingProgress(
            userId = userId,
            chapterId = chapterId,
            lastReadPage = clampedPage,
            totalPages = safeTotal,
            progressPercentage = pct,
            isCompleted = isCompleted,
            lastReadAt = now,
            chapterNumber = chapterNumber,
            chapterTitle = chapterTitle,
            mangaTitle = mangaTitle,
            coverUrl = coverUrl,
            categoryName = category.name,
            statusName = status.name,
            scanlationGroup = scanlationGroup
        )

        if (updatedRows == 0) {
            dao.upsertProgress(
                ReadingProgressEntity(
                    userId = userId,
                    mangaId = mangaId,
                    chapterId = chapterId,
                    chapterNumber = chapterNumber,
                    chapterTitle = chapterTitle,
                    lastReadPage = clampedPage,
                    totalPages = safeTotal,
                    progressPercentage = pct,
                    isCompleted = isCompleted,
                    lastReadAt = now,
                    mangaTitle = mangaTitle,
                    coverUrl = coverUrl,
                    categoryName = category.name,
                    statusName = status.name,
                    scanlationGroup = scanlationGroup
                )
            )
        }
    }

    fun saveReadingProgressAsync(
        userId: String,
        mangaId: String,
        mangaTitle: String,
        coverUrl: String?,
        category: ComicCategory,
        status: ComicStatus,
        chapterId: String,
        chapterNumber: String,
        chapterTitle: String?,
        scanlationGroup: String?,
        lastReadPage: Int,
        totalPages: Int
    ) {
        persistScope.launch {
            saveReadingProgress(
                userId = userId,
                mangaId = mangaId,
                mangaTitle = mangaTitle,
                coverUrl = coverUrl,
                category = category,
                status = status,
                chapterId = chapterId,
                chapterNumber = chapterNumber,
                chapterTitle = chapterTitle,
                scanlationGroup = scanlationGroup,
                lastReadPage = lastReadPage,
                totalPages = totalPages
            )
        }
    }

    suspend fun clearHistory(userId: String) {
        if (userId.isBlank()) return
        dao.clearHistoryForUser(userId)
    }

    private fun ReadingProgressEntity.toDomain() = ReadingProgress(
        id = id,
        userId = userId,
        mangaId = mangaId,
        mangaTitle = mangaTitle,
        coverUrl = coverUrl,
        category = safeCategory(categoryName),
        status = safeStatus(statusName),
        chapterId = chapterId,
        chapterNumber = chapterNumber,
        chapterTitle = chapterTitle,
        scanlationGroup = scanlationGroup,
        lastReadPage = lastReadPage,
        totalPages = totalPages,
        progressPercentage = progressPercentage,
        isCompleted = isCompleted,
        lastReadAt = lastReadAt
    )

    private fun safeCategory(name: String): ComicCategory =
        runCatching { ComicCategory.valueOf(name) }.getOrDefault(ComicCategory.MANGA)

    private fun safeStatus(name: String): ComicStatus =
        runCatching { ComicStatus.valueOf(name) }.getOrDefault(ComicStatus.UNKNOWN)

    companion object {
        const val GUEST_USER_ID = "guest_local"
    }
}
