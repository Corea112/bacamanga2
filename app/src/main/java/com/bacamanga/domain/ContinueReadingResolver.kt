package com.bacamanga.domain

import com.bacamanga.domain.model.ChapterItem
import com.bacamanga.domain.model.ContinueTarget
import com.bacamanga.domain.model.ReadingProgress

object ContinueReadingResolver {

    /**
     * Sorts chapters in true ascending reading order primarily by numeric chapter number,
     * falling back to numeric volume, publication timestamp, and chapter ID stability.
     * Avoids naive lexicographical sorting ("10" < "2") and MangaDex null-volume quirks.
     */
    fun sortChaptersAscending(chapters: List<ChapterItem>): List<ChapterItem> {
        return chapters.sortedWith(
            compareBy<ChapterItem>(
                { it.chapterNumber.toDoubleOrNull() ?: Double.MAX_VALUE },
                { it.volume?.toDoubleOrNull() ?: Double.MAX_VALUE },
                { it.publishedAt },
                { it.id }
            )
        )
    }

    /**
     * Resolves the exact action for "Continue Reading / Lanjutkan Membaca" following:
     * - Kondisi A: Last read chapter is incomplete -> resume same chapter at lastReadPage
     * - Kondisi B: Last read chapter is completed -> advance to next available Indonesian chapter
     * - Kondisi C: Never read before -> start from earliest available Indonesian chapter
     * - Kondisi D: Completed latest available chapter and no next chapter exists -> UpToDate
     */
    fun resolve(
        mangaId: String,
        chapters: List<ChapterItem>,
        latestProgress: ReadingProgress?
    ): ContinueTarget? {
        if (chapters.isEmpty()) {
            // Even if chapter list failed or isn't loaded yet, Kondisi A can still resume directly
            return if (latestProgress != null && !latestProgress.isCompleted) {
                ContinueTarget.ResumeChapter(
                    mangaId = mangaId,
                    chapterId = latestProgress.chapterId,
                    chapterNumber = latestProgress.chapterNumber.ifBlank { "1" },
                    startPage = latestProgress.lastReadPage,
                    totalPages = latestProgress.totalPages
                )
            } else {
                null
            }
        }

        val sortedAscending = sortChaptersAscending(chapters)

        // Kondisi C: Pengguna belum pernah membaca komik ini
        if (latestProgress == null) {
            val first = sortedAscending.first()
            return ContinueTarget.StartFromFirst(
                mangaId = mangaId,
                chapterId = first.id,
                chapterNumber = first.chapterNumber.ifBlank { "1" }
            )
        }

        // Kondisi A: Chapter terakhir masih belum selesai
        if (!latestProgress.isCompleted) {
            return ContinueTarget.ResumeChapter(
                mangaId = mangaId,
                chapterId = latestProgress.chapterId,
                chapterNumber = latestProgress.chapterNumber.ifBlank { "1" },
                startPage = latestProgress.lastReadPage,
                totalPages = latestProgress.totalPages
            )
        }

        // Kondisi B / D: Chapter terakhir sudah selesai -> cari chapter berikutnya
        val completedIdx = sortedAscending.indexOfFirst { it.id == latestProgress.chapterId }
        val completedNumber = sortedAscending.getOrNull(completedIdx)?.chapterNumber?.toDoubleOrNull()
            ?: latestProgress.chapterNumber.toDoubleOrNull()

        val nextChapter: ChapterItem? = when {
            completedNumber != null -> {
                // Skip alternate scanlation duplicates of the exact same chapter number
                sortedAscending.firstOrNull { candidate ->
                    val candidateNum = candidate.chapterNumber.toDoubleOrNull()
                    candidateNum != null && candidateNum > completedNumber
                } ?: if (completedIdx in 0 until sortedAscending.lastIndex) {
                    sortedAscending[completedIdx + 1]
                } else {
                    null
                }
            }
            completedIdx in 0 until sortedAscending.lastIndex -> {
                sortedAscending[completedIdx + 1]
            }
            else -> null
        }

        return if (nextChapter != null) {
            // Kondisi B
            ContinueTarget.NextChapter(
                mangaId = mangaId,
                chapterId = nextChapter.id,
                chapterNumber = nextChapter.chapterNumber.ifBlank { "1" },
                previousChapterNumber = latestProgress.chapterNumber.ifBlank { "1" }
            )
        } else {
            // Kondisi D: Sudah mencapai chapter terbaru yang tersedia
            ContinueTarget.UpToDate(
                mangaId = mangaId,
                lastChapterNumber = latestProgress.chapterNumber.ifBlank {
                    sortedAscending.last().chapterNumber.ifBlank { "1" }
                }
            )
        }
    }
}
