package com.bacamanga.domain.model

import androidx.compose.runtime.Immutable

enum class ChapterReadStatus {
    UNREAD,
    READING,
    COMPLETED
}

@Immutable
sealed class ContinueTarget {
    data class ResumeChapter(
        val mangaId: String,
        val chapterId: String,
        val chapterNumber: String,
        val startPage: Int,
        val totalPages: Int
    ) : ContinueTarget()

    data class NextChapter(
        val mangaId: String,
        val chapterId: String,
        val chapterNumber: String,
        val previousChapterNumber: String
    ) : ContinueTarget()

    data class StartFromFirst(
        val mangaId: String,
        val chapterId: String,
        val chapterNumber: String
    ) : ContinueTarget()

    data class UpToDate(
        val mangaId: String,
        val lastChapterNumber: String
    ) : ContinueTarget()
}

@Immutable
data class FavoriteComic(
    val mangaId: String,
    val userId: String,
    val title: String,
    val coverUrl: String?,
    val category: ComicCategory,
    val status: ComicStatus,
    val latestChapter: String?,
    val addedAt: Long
)

@Immutable
data class ReadingProgress(
    val id: Long = 0,
    val userId: String,
    val mangaId: String,
    val mangaTitle: String,
    val coverUrl: String?,
    val category: ComicCategory,
    val status: ComicStatus,
    val chapterId: String,
    val chapterNumber: String,
    val chapterTitle: String?,
    val scanlationGroup: String?,
    val lastReadPage: Int,
    val totalPages: Int,
    val progressPercentage: Float,
    val isCompleted: Boolean,
    val lastReadAt: Long
) {
    val readStatus: ChapterReadStatus
        get() = if (isCompleted) ChapterReadStatus.COMPLETED else ChapterReadStatus.READING
}
