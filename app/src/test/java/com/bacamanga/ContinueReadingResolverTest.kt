package com.bacamanga

import com.bacamanga.domain.ContinueReadingResolver
import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ComicStatus
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.ReadingProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContinueReadingResolverTest {

    private fun chapter(
        id: String,
        num: String,
        volume: String? = null,
        publishedAt: String = "2026-01-01"
    ) = ChapterItem(
        id = id,
        chapterNumber = num,
        volume = volume,
        title = null,
        scanlationGroup = "IndoTL",
        publishedAt = publishedAt,
        pagesCount = 20
    )

    private fun progress(
        chapterId: String,
        chapterNumber: String,
        lastReadPage: Int,
        totalPages: Int,
        isCompleted: Boolean
    ) = ReadingProgress(
        id = 1L,
        userId = "user-1",
        mangaId = "manga-1",
        mangaTitle = "Judul Komik",
        coverUrl = null,
        category = ComicCategory.MANGA,
        status = ComicStatus.ONGOING,
        chapterId = chapterId,
        chapterNumber = chapterNumber,
        chapterTitle = null,
        scanlationGroup = "IndoTL",
        lastReadPage = lastReadPage,
        totalPages = totalPages,
        progressPercentage = if (isCompleted) 100f else ((lastReadPage + 1) * 100f / totalPages),
        isCompleted = isCompleted,
        lastReadAt = 1000L
    )

    @Test
    fun sortChaptersAscending_ordersNumericallyEvenWithNullVolumesAndDecimals() {
        val shuffled = listOf(
            chapter("ch10", "10", volume = null),
            chapter("ch2", "2", volume = "1"),
            chapter("ch10_5", "10.5", volume = null),
            chapter("ch1", "1", volume = "1")
        )

        val sorted = ContinueReadingResolver.sortChaptersAscending(shuffled)
        assertEquals(listOf("1", "2", "10", "10.5"), sorted.map { it.chapterNumber })
    }

    @Test
    fun resolve_kondisiC_startsFromEarliestChapterWhenNeverRead() {
        val chapters = listOf(
            chapter("ch3", "3"),
            chapter("ch1", "1"),
            chapter("ch2", "2")
        )

        val target = ContinueReadingResolver.resolve("manga-1", chapters, latestProgress = null)
        assertTrue(target is ContinueTarget.StartFromFirst)
        target as ContinueTarget.StartFromFirst
        assertEquals("ch1", target.chapterId)
        assertEquals("1", target.chapterNumber)
    }

    @Test
    fun resolve_kondisiA_resumesIncompleteChapterAtSavedPage() {
        val chapters = listOf(
            chapter("ch1", "1"),
            chapter("ch2", "2"),
            chapter("ch3", "3")
        )
        val latest = progress(
            chapterId = "ch2",
            chapterNumber = "2",
            lastReadPage = 7,
            totalPages = 20,
            isCompleted = false
        )

        val target = ContinueReadingResolver.resolve("manga-1", chapters, latestProgress = latest)
        assertTrue(target is ContinueTarget.ResumeChapter)
        target as ContinueTarget.ResumeChapter
        assertEquals("ch2", target.chapterId)
        assertEquals(7, target.startPage)
    }

    @Test
    fun resolve_kondisiB_advancesToNextChapterAndSkipsDuplicateScanlation() {
        val chapters = listOf(
            chapter("ch1", "1"),
            chapter("ch2_groupA", "2"),
            chapter("ch2_groupB", "2"),
            chapter("ch3", "3")
        )
        val latest = progress(
            chapterId = "ch2_groupA",
            chapterNumber = "2",
            lastReadPage = 19,
            totalPages = 20,
            isCompleted = true
        )

        val target = ContinueReadingResolver.resolve("manga-1", chapters, latestProgress = latest)
        assertTrue(target is ContinueTarget.NextChapter)
        target as ContinueTarget.NextChapter
        assertEquals("ch3", target.chapterId)
        assertEquals("3", target.chapterNumber)
    }

    @Test
    fun resolve_kondisiD_returnsUpToDateWhenLatestChapterIsCompleted() {
        val chapters = listOf(
            chapter("ch1", "1"),
            chapter("ch2", "2"),
            chapter("ch10", "10")
        )
        val latest = progress(
            chapterId = "ch10",
            chapterNumber = "10",
            lastReadPage = 19,
            totalPages = 20,
            isCompleted = true
        )

        val target = ContinueReadingResolver.resolve("manga-1", chapters, latestProgress = latest)
        assertTrue(target is ContinueTarget.UpToDate)
        target as ContinueTarget.UpToDate
        assertEquals("10", target.lastChapterNumber)
    }
}
