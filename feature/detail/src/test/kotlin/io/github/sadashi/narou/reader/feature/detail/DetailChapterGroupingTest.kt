package io.github.sadashi.narou.reader.feature.detail

import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class DetailChapterGroupingTest {

    @Test
    fun `groupEpisodesByChapter returns empty list when episodes is empty`() {
        assertEquals(emptyList<EpisodeChapterSection>(), groupEpisodesByChapter(emptyList()))
    }

    @Test
    fun `groupEpisodesByChapter groups consecutive episodes by normalized chapter title`() {
        val episodes = listOf(
            episode(1, chapterTitle = null),
            episode(2, chapterTitle = "  "),
            episode(3, chapterTitle = "第一章"),
            episode(4, chapterTitle = " 第一章 "),
            episode(5, chapterTitle = "第二章"),
            episode(6, chapterTitle = "第一章"),
        )

        val sections = groupEpisodesByChapter(episodes)

        assertEquals(4, sections.size)
        assertEquals(null, sections[0].chapterTitle)
        assertEquals(listOf(1, 2), sections[0].episodes.map { it.episodeNumber })

        assertEquals("第一章", sections[1].chapterTitle)
        assertEquals(listOf(3, 4), sections[1].episodes.map { it.episodeNumber })

        assertEquals("第二章", sections[2].chapterTitle)
        assertEquals(listOf(5), sections[2].episodes.map { it.episodeNumber })

        assertEquals("第一章", sections[3].chapterTitle)
        assertEquals(listOf(6), sections[3].episodes.map { it.episodeNumber })
    }

    private fun episode(number: Int, chapterTitle: String?) = EpisodeSummary(
        ncode = "n1234ab",
        episodeNumber = number,
        title = "第${number}話",
        chapterTitle = chapterTitle,
        lastUpdatedAt = "2026/12/06 10:00",
    )
}
