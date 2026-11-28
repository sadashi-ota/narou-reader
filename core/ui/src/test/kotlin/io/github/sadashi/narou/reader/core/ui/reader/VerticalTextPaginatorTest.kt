package io.github.sadashi.narou.reader.core.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VerticalTextPaginatorTest {
    @Test
    fun `paginate splits long paragraph into columns and pages`() {
        val pages = VerticalTextPaginator.paginate(
            paragraphs = listOf("あいうえおかきくけこさしすせそ"),
            charsPerColumn = 5,
            columnsPerPage = 2,
        )
        assertEquals(2, pages.size)
        assertEquals(2, pages[0].columns.size)
        assertEquals(1, pages[1].columns.size)
        assertEquals(listOf("あ", "い", "う", "え", "お"), pages[0].columns[0].map { it.text })
        assertEquals(listOf("か", "き", "く", "け", "こ"), pages[0].columns[1].map { it.text })
        assertEquals(listOf("さ", "し", "す", "せ", "そ"), pages[1].columns[0].map { it.text })
    }

    @Test
    fun `paginate hangs punctuation at bottom of full column`() {
        val pages = VerticalTextPaginator.paginate(
            paragraphs = listOf("あいうえお。かき"),
            charsPerColumn = 5,
            columnsPerPage = 3,
        )
        assertEquals(1, pages.size)
        assertEquals(2, pages[0].columns.size)
        assertEquals("。", pages[0].columns[0].last().text)
        assertTrue(pages[0].columns[0].last().isHanging)
        assertEquals(listOf("か", "き"), pages[0].columns[1].map { it.text })
    }

    @Test
    fun `paginate classifies rotated brackets and punctuation`() {
        assertEquals(GlyphStyle.ROTATED_90, VerticalTextPaginator.classifyGlyph('「'))
        assertEquals(GlyphStyle.ROTATED_90, VerticalTextPaginator.classifyGlyph('ー'))
        assertEquals(GlyphStyle.PUNCTUATION, VerticalTextPaginator.classifyGlyph('、'))
        assertEquals(GlyphStyle.SMALL_KANA, VerticalTextPaginator.classifyGlyph('っ'))
        assertEquals(GlyphStyle.UPRIGHT, VerticalTextPaginator.classifyGlyph('漢'))
    }
}
