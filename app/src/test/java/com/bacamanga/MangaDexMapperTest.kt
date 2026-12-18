package com.bacamanga

import com.bacamanga.data.remote.mangadex.AtHomeChapterDto
import com.bacamanga.data.remote.mangadex.AtHomeServerResponse
import com.bacamanga.data.remote.mangadex.ChapterAttributesDto
import com.bacamanga.data.remote.mangadex.ChapterDataDto
import com.bacamanga.data.remote.mangadex.MangaDexMapper
import com.bacamanga.data.remote.mangadex.RelationshipDto
import com.bacamanga.domain.model.ComicCategory
import com.bacamanga.domain.model.ImageQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MangaDexMapperTest {

    @Test
    fun `category classification matches originalLanguage accurately`() {
        assertEquals(ComicCategory.MANGA, ComicCategory.fromOriginalLanguage("ja"))
        assertEquals(ComicCategory.MANHWA, ComicCategory.fromOriginalLanguage("ko"))
        assertEquals(ComicCategory.MANHUA, ComicCategory.fromOriginalLanguage("zh"))
        assertEquals(ComicCategory.MANHUA, ComicCategory.fromOriginalLanguage("zh-hk"))
        assertEquals(ComicCategory.OTHER, ComicCategory.fromOriginalLanguage("en"))
    }

    @Test
    fun `toChapterItem filters out non-Indonesian, unavailable, external, and zero-page chapters`() {
        val enChapter = ChapterDataDto(
            id = "ch-en",
            type = "chapter",
            attributes = ChapterAttributesDto(
                chapter = "10",
                translatedLanguage = "en",
                pages = 20
            )
        )
        val unavailableChapter = ChapterDataDto(
            id = "ch-unavail",
            type = "chapter",
            attributes = ChapterAttributesDto(
                chapter = "11",
                translatedLanguage = "id",
                isUnavailable = true,
                pages = 20
            )
        )
        val externalChapter = ChapterDataDto(
            id = "ch-ext",
            type = "chapter",
            attributes = ChapterAttributesDto(
                chapter = "12",
                translatedLanguage = "id",
                externalUrl = "https://mangaplus.shueisha.co.jp/viewer/1",
                pages = 0
            )
        )
        val idChapter = ChapterDataDto(
            id = "ch-id",
            type = "chapter",
            attributes = ChapterAttributesDto(
                chapter = "10",
                title = "Pertarungan",
                translatedLanguage = "id",
                isUnavailable = false,
                pages = 20
            ),
            relationships = listOf(
                RelationshipDto(
                    id = "grp-1",
                    type = "scanlation_group",
                    attributes = mapOf("name" to "Tim Komikindo")
                )
            )
        )

        assertNull(MangaDexMapper.toChapterItem(enChapter))
        assertNull(MangaDexMapper.toChapterItem(unavailableChapter))
        assertNull(MangaDexMapper.toChapterItem(externalChapter))

        val mapped = MangaDexMapper.toChapterItem(idChapter)
        assertNotNull(mapped)
        assertEquals("ch-id", mapped?.id)
        assertEquals("Tim Komikindo", mapped?.scanlationGroup)

        val latestInfo = MangaDexMapper.toLatestChapterInfo(idChapter)
        assertNotNull(latestInfo)
        assertEquals("ch-id", latestInfo?.chapterId)
        assertEquals("id", latestInfo?.chapterLanguage)
        assertEquals(20, latestInfo?.pagesCount)
    }

    @Test
    fun `toChapterPages builds data-saver and original urls from at-home response`() {
        val response = AtHomeServerResponse(
            result = "ok",
            baseUrl = "https://uploads.mangadex.org",
            chapter = AtHomeChapterDto(
                hash = "abc123",
                data = listOf("1.png", "2.png"),
                dataSaver = listOf("1-ds.jpg", "2-ds.jpg")
            )
        )

        val dataSaver = MangaDexMapper.toChapterPages("ch-1", response, ImageQuality.DATA_SAVER)
        assertEquals(
            listOf(
                "https://uploads.mangadex.org/data-saver/abc123/1-ds.jpg",
                "https://uploads.mangadex.org/data-saver/abc123/2-ds.jpg"
            ),
            dataSaver.imageUrls
        )

        val original = MangaDexMapper.toChapterPages("ch-1", response, ImageQuality.ORIGINAL)
        assertEquals(
            listOf(
                "https://uploads.mangadex.org/data/abc123/1.png",
                "https://uploads.mangadex.org/data/abc123/2.png"
            ),
            original.imageUrls
        )
    }
}
