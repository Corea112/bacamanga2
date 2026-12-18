package com.bacamanga.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "favorite_comics",
    indices = [Index(value = ["userId", "mangaId"], unique = true)]
)
data class FavoriteComicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val mangaId: String,
    val title: String,
    val coverUrl: String?,
    val categoryName: String,
    val statusName: String,
    val latestChapter: String?,
    val addedAt: Long
)

@Entity(
    tableName = "reading_progress",
    indices = [
        Index(value = ["userId", "chapterId"], unique = true),
        Index(value = ["userId", "mangaId", "lastReadAt"])
    ]
)
data class ReadingProgressEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val mangaId: String,
    val chapterId: String,
    val chapterNumber: String,
    val chapterTitle: String?,
    val lastReadPage: Int,
    val totalPages: Int,
    val progressPercentage: Float,
    val isCompleted: Boolean,
    val lastReadAt: Long,
    val mangaTitle: String,
    val coverUrl: String?,
    val categoryName: String,
    val statusName: String,
    val scanlationGroup: String?
)
