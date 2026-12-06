package io.github.sadashi.narou.reader.feature.episode

import io.github.sadashi.narou.reader.core.model.EpisodeDetail
import io.github.sadashi.narou.reader.core.model.EpisodeUpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeParagraphMapperTest {

    @Test
    fun `maps horizontal item index and canonical paragraph index consistently with preface and afterword`() {
        val episode = EpisodeDetail(
            ncode = "n1234ab",
            novelTitle = "作品",
            author = "作者",
            episodeNumber = 1,
            totalEpisodes = 1,
            episodeTitle = "第1話",
            prefaceParagraphs = listOf("前書き1", "前書き2"),
            bodyParagraphs = listOf("本文1", "本文2", "本文3"),
            afterwordParagraphs = listOf("後書き1"),
            lastUpdatedAt = "2026/12/01 10:00",
            isFromDatabase = true,
            updateStatus = EpisodeUpdateStatus.LATEST,
            hasPrevious = false,
            hasNext = false,
        )

        val combined = EpisodeParagraphMapper.buildCombinedParagraphs(episode)
        // [0..1]=preface, [2..4]=separator, [5..7]=body, [8..10]=separator, [11]=afterword
        assertEquals(12, combined.size)
        assertEquals("本文1", combined[5])
        assertEquals("後書き1", combined[11])

        // Horizontal items: 0,1=preface, 2=divider, 3,4,5=body, 6=divider, 7=afterword, 8=footer
        assertEquals(0, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 0))
        assertEquals(3, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 2))
        assertEquals(5, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 3))
        assertEquals(7, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 5))
        assertEquals(9, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 6))
        assertEquals(11, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 7))
        assertEquals(11, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 8))

        assertEquals(0, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 0))
        assertEquals(2, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 2))
        assertEquals(2, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 4))
        assertEquals(3, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 5))
        assertEquals(5, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 7))
        assertEquals(6, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 8))
        assertEquals(7, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 11))

        assertTrue(EpisodeParagraphMapper.isTextParagraph(episode, 0))
        assertFalse(EpisodeParagraphMapper.isTextParagraph(episode, 3))
        assertTrue(EpisodeParagraphMapper.isTextParagraph(episode, 5))
        assertFalse(EpisodeParagraphMapper.isTextParagraph(episode, 9))
        assertTrue(EpisodeParagraphMapper.isTextParagraph(episode, 11))
    }

    @Test
    fun `maps body only episode 1 to 1`() {
        val episode = EpisodeDetail(
            ncode = "n1234ab",
            novelTitle = "作品",
            author = "作者",
            episodeNumber = 1,
            totalEpisodes = 1,
            episodeTitle = "第1話",
            bodyParagraphs = listOf("本文1", "本文2"),
            lastUpdatedAt = "2026/12/01 10:00",
            isFromDatabase = true,
            updateStatus = EpisodeUpdateStatus.LATEST,
            hasPrevious = false,
            hasNext = false,
        )

        assertEquals(0, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 0))
        assertEquals(1, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 1))
        assertEquals(1, EpisodeParagraphMapper.horizontalItemIndexToParagraphIndex(episode, 2))
        assertEquals(0, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 0))
        assertEquals(1, EpisodeParagraphMapper.paragraphIndexToHorizontalItemIndex(episode, 1))
    }
}
