package com.bacamanga.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CollectionDao {

    // Favorites per user
    @Query("SELECT * FROM favorite_comics WHERE userId = :userId ORDER BY addedAt DESC")
    fun observeFavorites(userId: String): Flow<List<FavoriteComicEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_comics WHERE userId = :userId AND mangaId = :mangaId)")
    fun observeIsFavorite(userId: String, mangaId: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(entity: FavoriteComicEntity)

    @Query("DELETE FROM favorite_comics WHERE userId = :userId AND mangaId = :mangaId")
    suspend fun removeFavorite(userId: String, mangaId: String)

    // Reading Progress per user & chapter
    @Query("SELECT * FROM reading_progress WHERE userId = :userId AND chapterId = :chapterId LIMIT 1")
    suspend fun getProgressForChapter(userId: String, chapterId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE userId = :userId AND mangaId = :mangaId ORDER BY lastReadAt DESC")
    fun observeProgressForManga(userId: String, mangaId: String): Flow<List<ReadingProgressEntity>>

    @Query("SELECT * FROM reading_progress WHERE userId = :userId ORDER BY lastReadAt DESC")
    fun observeAllHistoryForUser(userId: String): Flow<List<ReadingProgressEntity>>

    /**
     * Returns the most recently read chapter entry per mangaId for the given userId,
     * ordered by lastReadAt descending.
     */
    @Query(
        """
        SELECT rp.* FROM reading_progress rp
        INNER JOIN (
            SELECT mangaId, MAX(lastReadAt) AS maxTime
            FROM reading_progress
            WHERE userId = :userId
            GROUP BY mangaId
        ) latest ON rp.mangaId = latest.mangaId AND rp.lastReadAt = latest.maxTime
        WHERE rp.userId = :userId
        ORDER BY rp.lastReadAt DESC
        """
    )
    fun observeLatestProgressPerManga(userId: String): Flow<List<ReadingProgressEntity>>

    @Query(
        """
        SELECT * FROM reading_progress
        WHERE userId = :userId AND mangaId = :mangaId
        ORDER BY lastReadAt DESC
        LIMIT 1
        """
    )
    suspend fun getLatestProgressForManga(userId: String, mangaId: String): ReadingProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProgress(entity: ReadingProgressEntity)

    @Query(
        """
        UPDATE reading_progress
        SET lastReadPage = :lastReadPage,
            totalPages = :totalPages,
            progressPercentage = :progressPercentage,
            isCompleted = :isCompleted,
            lastReadAt = :lastReadAt,
            chapterNumber = :chapterNumber,
            chapterTitle = :chapterTitle,
            mangaTitle = :mangaTitle,
            coverUrl = :coverUrl,
            categoryName = :categoryName,
            statusName = :statusName,
            scanlationGroup = :scanlationGroup
        WHERE userId = :userId AND chapterId = :chapterId
        """
    )
    suspend fun updateExistingProgress(
        userId: String,
        chapterId: String,
        lastReadPage: Int,
        totalPages: Int,
        progressPercentage: Float,
        isCompleted: Boolean,
        lastReadAt: Long,
        chapterNumber: String,
        chapterTitle: String?,
        mangaTitle: String,
        coverUrl: String?,
        categoryName: String,
        statusName: String,
        scanlationGroup: String?
    ): Int

    @Query("DELETE FROM reading_progress WHERE userId = :userId")
    suspend fun clearHistoryForUser(userId: String)
}
