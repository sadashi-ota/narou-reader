package io.github.sadashi.narou.reader.core.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LazyListScrollbarCalculatorTest {
    @Test
    fun `returns null when list is empty or not scrollable`() {
        val emptyMetrics = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 0,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItems = emptyList(),
            cachedItemSizes = emptyMap(),
            mainAxisItemSpacing = 0,
            beforeContentPadding = 0,
            afterContentPadding = 0,
            viewportHeight = 500,
            canScrollBackward = false,
            canScrollForward = false,
            trackHeightPx = 500f,
            minThumbHeightPx = 36f,
        )
        assertNull(emptyMetrics)

        val nonScrollableMetrics = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 3,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(
                VisibleItemMetrics(0, 0, 100),
                VisibleItemMetrics(1, 100, 100),
                VisibleItemMetrics(2, 200, 100),
            ),
            cachedItemSizes = mapOf(0 to 100, 1 to 100, 2 to 100),
            mainAxisItemSpacing = 0,
            beforeContentPadding = 0,
            afterContentPadding = 0,
            viewportHeight = 500,
            canScrollBackward = false,
            canScrollForward = false,
            trackHeightPx = 500f,
            minThumbHeightPx = 36f,
        )
        assertNull(nonScrollableMetrics)
    }

    @Test
    fun `positions thumb at top, middle, and bottom accurately`() {
        val cached = (0 until 10).associateWith { 100 }
        // totalContentHeight = 10 * 100 = 1000, viewport = 200, maxScroll = 800
        // thumbHeight = (200 / 1000) * 500 = 100, maxThumbOffset = 400

        val atTop = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 10,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(VisibleItemMetrics(0, 0, 100), VisibleItemMetrics(1, 100, 100)),
            cachedItemSizes = cached,
            mainAxisItemSpacing = 0,
            beforeContentPadding = 0,
            afterContentPadding = 0,
            viewportHeight = 200,
            canScrollBackward = false,
            canScrollForward = true,
            trackHeightPx = 500f,
            minThumbHeightPx = 36f,
        )
        assertNotNull(atTop)
        assertEquals(100f, atTop!!.thumbHeightPx, 0.01f)
        assertEquals(0f, atTop.thumbOffsetPx, 0.01f)

        // Scroll offset = 400 (item 4 at offset 0) -> fraction = 0.5 -> thumbOffset = 200
        val atMiddle = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 10,
            firstVisibleItemIndex = 4,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(VisibleItemMetrics(4, 0, 100), VisibleItemMetrics(5, 100, 100)),
            cachedItemSizes = cached,
            mainAxisItemSpacing = 0,
            beforeContentPadding = 0,
            afterContentPadding = 0,
            viewportHeight = 200,
            canScrollBackward = true,
            canScrollForward = true,
            trackHeightPx = 500f,
            minThumbHeightPx = 36f,
        )
        assertNotNull(atMiddle)
        assertEquals(200f, atMiddle!!.thumbOffsetPx, 0.01f)

        val atBottom = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 10,
            firstVisibleItemIndex = 8,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(VisibleItemMetrics(8, 0, 100), VisibleItemMetrics(9, 100, 100)),
            cachedItemSizes = cached,
            mainAxisItemSpacing = 0,
            beforeContentPadding = 0,
            afterContentPadding = 0,
            viewportHeight = 200,
            canScrollBackward = true,
            canScrollForward = false,
            trackHeightPx = 500f,
            minThumbHeightPx = 36f,
        )
        assertNotNull(atBottom)
        assertEquals(400f, atBottom!!.thumbOffsetPx, 0.01f)
    }

    @Test
    fun `ignores pinned stickyHeader in visibleItems and uses firstVisibleItemIndex`() {
        val cached = (0 until 10).associateWith { 100 }
        // Sticky header at index 1 is pinned at top of visibleItems, while list has scrolled to item 5
        val metrics = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 10,
            firstVisibleItemIndex = 5,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(
                VisibleItemMetrics(index = 1, offset = 0, size = 100),
                VisibleItemMetrics(index = 5, offset = 0, size = 100),
                VisibleItemMetrics(index = 6, offset = 100, size = 100),
            ),
            cachedItemSizes = cached,
            mainAxisItemSpacing = 0,
            beforeContentPadding = 0,
            afterContentPadding = 0,
            viewportHeight = 200,
            canScrollBackward = true,
            canScrollForward = true,
            trackHeightPx = 500f,
            minThumbHeightPx = 36f,
        )!!

        // scrollOffset = 500 / maxScroll 800 = 0.625 -> thumbOffset = 0.625 * 400 = 250
        assertEquals(250f, metrics.thumbOffsetPx, 0.01f)
    }

    @Test
    fun `enforces minimum thumb height for very long content`() {
        val cached = (0 until 200).associateWith { 100 }
        val metrics = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 200,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(VisibleItemMetrics(0, 0, 100)),
            cachedItemSizes = cached,
            mainAxisItemSpacing = 8,
            beforeContentPadding = 16,
            afterContentPadding = 16,
            viewportHeight = 500,
            canScrollBackward = false,
            canScrollForward = true,
            trackHeightPx = 480f,
            minThumbHeightPx = 40f,
        )
        assertNotNull(metrics)
        assertEquals(40f, metrics!!.thumbHeightPx, 0.01f)
    }

    @Test
    fun `thumb offset has zero discontinuity across item boundaries with spacing`() {
        val cached = mapOf(0 to 80, 1 to 120, 2 to 100, 3 to 100, 4 to 100)
        val spacing = 10

        val justBeforeBoundary = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 5,
            firstVisibleItemIndex = 0,
            firstVisibleItemScrollOffset = 89,
            visibleItems = listOf(VisibleItemMetrics(0, -89, 80), VisibleItemMetrics(1, 1, 120)),
            cachedItemSizes = cached,
            mainAxisItemSpacing = spacing,
            beforeContentPadding = 16,
            afterContentPadding = 16,
            viewportHeight = 200,
            canScrollBackward = true,
            canScrollForward = true,
            trackHeightPx = 400f,
            minThumbHeightPx = 36f,
        )!!

        val justAtBoundary = LazyListScrollbarCalculator.calculateMetrics(
            totalItemsCount = 5,
            firstVisibleItemIndex = 1,
            firstVisibleItemScrollOffset = 0,
            visibleItems = listOf(VisibleItemMetrics(1, 0, 120), VisibleItemMetrics(2, 130, 100)),
            cachedItemSizes = cached,
            mainAxisItemSpacing = spacing,
            beforeContentPadding = 16,
            afterContentPadding = 16,
            viewportHeight = 200,
            canScrollBackward = true,
            canScrollForward = true,
            trackHeightPx = 400f,
            minThumbHeightPx = 36f,
        )!!

        assertTrue(justAtBoundary.thumbOffsetPx >= justBeforeBoundary.thumbOffsetPx)
        assertEquals(justBeforeBoundary.thumbOffsetPx, justAtBoundary.thumbOffsetPx, 1.5f)
    }

    @Test
    fun `calculateScrollTarget maps fraction back to item index and offset`() {
        val cached = mapOf(0 to 100, 1 to 200, 2 to 100, 3 to 100)
        // total = 500 + 3*10 = 530, viewport = 230 -> maxScroll = 300

        assertEquals(
            ScrollTarget(0, 0),
            LazyListScrollbarCalculator.calculateScrollTarget(
                fraction = 0f,
                totalItemsCount = 4,
                cachedItemSizes = cached,
                fallbackItemSize = 125f,
                mainAxisItemSpacing = 10,
                maxScrollOffset = 300f,
            ),
        )

        // fraction 0.5 -> targetOffset = 150 -> item 0 takes 110 (100+10), item 1 gets offset 40
        assertEquals(
            ScrollTarget(1, 40),
            LazyListScrollbarCalculator.calculateScrollTarget(
                fraction = 0.5f,
                totalItemsCount = 4,
                cachedItemSizes = cached,
                fallbackItemSize = 125f,
                mainAxisItemSpacing = 10,
                maxScrollOffset = 300f,
            ),
        )

        assertEquals(
            ScrollTarget(3, 100),
            LazyListScrollbarCalculator.calculateScrollTarget(
                fraction = 1f,
                totalItemsCount = 4,
                cachedItemSizes = cached,
                fallbackItemSize = 125f,
                mainAxisItemSpacing = 10,
                maxScrollOffset = 300f,
            ),
        )
    }
}
