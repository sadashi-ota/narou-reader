package io.github.sadashi.narou.reader.core.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal data class VisibleItemMetrics(
    val index: Int,
    val offset: Int,
    val size: Int,
)

internal data class ScrollbarMetrics(
    val thumbOffsetPx: Float,
    val thumbHeightPx: Float,
    val totalContentHeight: Float,
    val maxScrollOffset: Float,
)

internal data class ScrollTarget(
    val itemIndex: Int,
    val itemScrollOffset: Int,
)

internal object LazyListScrollbarCalculator {
    fun calculateMetrics(
        totalItemsCount: Int,
        firstVisibleItemIndex: Int,
        firstVisibleItemScrollOffset: Int,
        visibleItems: List<VisibleItemMetrics>,
        cachedItemSizes: Map<Int, Int>,
        mainAxisItemSpacing: Int,
        beforeContentPadding: Int,
        afterContentPadding: Int,
        viewportHeight: Int,
        canScrollBackward: Boolean,
        canScrollForward: Boolean,
        trackHeightPx: Float,
        minThumbHeightPx: Float,
    ): ScrollbarMetrics? {
        if (
            totalItemsCount <= 0 ||
            visibleItems.isEmpty() ||
            viewportHeight <= 0 ||
            trackHeightPx <= 0f ||
            (!canScrollBackward && !canScrollForward)
        ) {
            return null
        }

        val estimatedItemSize = averageItemSize(visibleItems, cachedItemSizes)
        val totalItemSizes = sumItemSizes(
            startIndex = 0,
            endExclusive = totalItemsCount,
            cachedItemSizes = cachedItemSizes,
            fallbackSize = estimatedItemSize,
        )
        val totalSpacing = (totalItemsCount - 1).coerceAtLeast(0) * mainAxisItemSpacing.toFloat()
        val totalContentHeight = (beforeContentPadding + totalItemSizes + totalSpacing + afterContentPadding)
            .coerceAtLeast(viewportHeight.toFloat())
        val maxScrollOffset = (totalContentHeight - viewportHeight).coerceAtLeast(1f)

        val safeFirstIndex = firstVisibleItemIndex.coerceIn(0, totalItemsCount - 1)
        val fraction = when {
            !canScrollBackward -> 0f
            !canScrollForward -> 1f
            else -> {
                val itemsBeforeFirst = sumItemSizes(
                    startIndex = 0,
                    endExclusive = safeFirstIndex,
                    cachedItemSizes = cachedItemSizes,
                    fallbackSize = estimatedItemSize,
                )
                val spacingBeforeFirst = safeFirstIndex * mainAxisItemSpacing.toFloat()
                val currentScrollOffset = (
                    itemsBeforeFirst + spacingBeforeFirst + firstVisibleItemScrollOffset.coerceAtLeast(0)
                    ).coerceIn(0f, maxScrollOffset)
                (currentScrollOffset / maxScrollOffset).coerceIn(0f, 1f)
            }
        }

        val clampedMinThumb = minThumbHeightPx.coerceIn(1f, trackHeightPx)
        val rawThumbHeight = (viewportHeight.toFloat() / totalContentHeight) * trackHeightPx
        val thumbHeightPx = rawThumbHeight.coerceIn(clampedMinThumb, trackHeightPx)
        val maxThumbOffset = (trackHeightPx - thumbHeightPx).coerceAtLeast(0f)
        val thumbOffsetPx = fraction * maxThumbOffset

        return ScrollbarMetrics(
            thumbOffsetPx = thumbOffsetPx,
            thumbHeightPx = thumbHeightPx,
            totalContentHeight = totalContentHeight,
            maxScrollOffset = maxScrollOffset,
        )
    }

    fun calculateScrollTarget(
        fraction: Float,
        totalItemsCount: Int,
        cachedItemSizes: Map<Int, Int>,
        fallbackItemSize: Float,
        mainAxisItemSpacing: Int,
        maxScrollOffset: Float,
    ): ScrollTarget {
        if (totalItemsCount <= 0) return ScrollTarget(0, 0)
        val clampedFraction = fraction.coerceIn(0f, 1f)
        if (clampedFraction <= 0f) return ScrollTarget(0, 0)

        val lastIndex = totalItemsCount - 1
        if (clampedFraction >= 1f) {
            val lastSize = cachedItemSizes[lastIndex]?.toFloat() ?: fallbackItemSize
            return ScrollTarget(lastIndex, lastSize.toInt().coerceAtLeast(0))
        }

        val targetOffset = clampedFraction * maxScrollOffset.coerceAtLeast(1f)
        var accumulated = 0f
        for (i in 0 until totalItemsCount) {
            val itemSize = cachedItemSizes[i]?.toFloat() ?: fallbackItemSize
            val spacing = if (i < lastIndex) mainAxisItemSpacing.toFloat() else 0f
            val step = itemSize + spacing
            if (accumulated + step > targetOffset || i == lastIndex) {
                val offsetInItem = (targetOffset - accumulated).toInt().coerceAtLeast(0)
                return ScrollTarget(i, offsetInItem)
            }
            accumulated += step
        }
        return ScrollTarget(lastIndex, 0)
    }

    fun averageItemSize(
        visibleItems: List<VisibleItemMetrics>,
        cachedItemSizes: Map<Int, Int>,
    ): Float {
        if (cachedItemSizes.isNotEmpty()) {
            return cachedItemSizes.values.average().toFloat().coerceAtLeast(1f)
        }
        if (visibleItems.isNotEmpty()) {
            return visibleItems.map { it.size }.average().toFloat().coerceAtLeast(1f)
        }
        return 1f
    }

    private fun sumItemSizes(
        startIndex: Int,
        endExclusive: Int,
        cachedItemSizes: Map<Int, Int>,
        fallbackSize: Float,
    ): Float {
        var total = 0f
        for (i in startIndex until endExclusive) {
            total += cachedItemSizes[i]?.toFloat() ?: fallbackSize
        }
        return total
    }
}

/**
 * [LazyColumn] 向けの縦方向スクロールバー。ドラッグによる高速スクロールにも対応する。
 */
@Composable
fun LazyListVerticalScrollbar(
    listState: LazyListState,
    modifier: Modifier = Modifier,
    thumbWidth: Dp = 4.dp,
    activeThumbWidth: Dp = 6.dp,
    touchTargetWidth: Dp = 20.dp,
    minThumbHeight: Dp = 36.dp,
    verticalPadding: Dp = 6.dp,
    endPadding: Dp = 3.dp,
    thumbColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
    activeThumbColor: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
    trackColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.1f),
) {
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val cachedItemSizes = remember(listState) { HashMap<Int, Int>() }
    var trackHeightPx by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val minThumbHeightPx = with(density) { minThumbHeight.toPx() }
    val thumbWidthPx = with(density) { thumbWidth.toPx() }

    val metrics by remember(listState, minThumbHeightPx) {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            if (cachedItemSizes.size > layoutInfo.totalItemsCount) {
                cachedItemSizes.keys.retainAll { it < layoutInfo.totalItemsCount }
            }
            val visibleItems = layoutInfo.visibleItemsInfo.map { item ->
                cachedItemSizes[item.index] = item.size
                VisibleItemMetrics(
                    index = item.index,
                    offset = item.offset,
                    size = item.size,
                )
            }
            LazyListScrollbarCalculator.calculateMetrics(
                totalItemsCount = layoutInfo.totalItemsCount,
                firstVisibleItemIndex = listState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
                visibleItems = visibleItems,
                cachedItemSizes = cachedItemSizes,
                mainAxisItemSpacing = layoutInfo.mainAxisItemSpacing,
                beforeContentPadding = layoutInfo.beforeContentPadding,
                afterContentPadding = layoutInfo.afterContentPadding,
                viewportHeight = layoutInfo.viewportSize.height,
                canScrollBackward = listState.canScrollBackward,
                canScrollForward = listState.canScrollForward,
                trackHeightPx = trackHeightPx,
                minThumbHeightPx = minThumbHeightPx,
            )
        }
    }

    val currentMetrics = metrics
    val isActive = isDragging || listState.isScrollInProgress
    val animatedThumbWidth by animateDpAsState(
        targetValue = if (isActive) activeThumbWidth else thumbWidth,
        label = "scrollbarThumbWidth",
    )
    val animatedThumbColor by animateColorAsState(
        targetValue = if (isActive) activeThumbColor else thumbColor,
        label = "scrollbarThumbColor",
    )

    var grabOffsetInThumb by remember { mutableFloatStateOf(0f) }

    fun scrollToPointerY(pointerY: Float, latest: ScrollbarMetrics) {
        val maxThumbOffset = (trackHeightPx - latest.thumbHeightPx).coerceAtLeast(1f)
        val targetFraction = ((pointerY - grabOffsetInThumb) / maxThumbOffset).coerceIn(0f, 1f)
        val fallbackSize = LazyListScrollbarCalculator.averageItemSize(
            visibleItems = emptyList(),
            cachedItemSizes = cachedItemSizes,
        )
        val layoutInfo = listState.layoutInfo
        val target = LazyListScrollbarCalculator.calculateScrollTarget(
            fraction = targetFraction,
            totalItemsCount = layoutInfo.totalItemsCount,
            cachedItemSizes = cachedItemSizes,
            fallbackItemSize = fallbackSize,
            mainAxisItemSpacing = layoutInfo.mainAxisItemSpacing,
            maxScrollOffset = latest.maxScrollOffset,
        )
        coroutineScope.launch {
            listState.scrollToItem(target.itemIndex, target.itemScrollOffset)
        }
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(top = verticalPadding, bottom = verticalPadding, end = endPadding)
            .width(touchTargetWidth)
            .onSizeChanged { trackHeightPx = it.height.toFloat() }
            .pointerInput(listState) {
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        val latest = metrics ?: return@detectVerticalDragGestures
                        isDragging = true
                        val hitPadding = 12.dp.toPx()
                        val inThumb = startOffset.y >= latest.thumbOffsetPx - hitPadding &&
                            startOffset.y <= latest.thumbOffsetPx + latest.thumbHeightPx + hitPadding
                        grabOffsetInThumb = if (inThumb) {
                            startOffset.y - latest.thumbOffsetPx
                        } else {
                            latest.thumbHeightPx / 2f
                        }
                        if (!inThumb) {
                            scrollToPointerY(startOffset.y, latest)
                        }
                    },
                    onVerticalDrag = { change, _ ->
                        val latest = metrics ?: return@detectVerticalDragGestures
                        change.consume()
                        scrollToPointerY(change.position.y, latest)
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        if (currentMetrics != null) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val trackW = thumbWidthPx
                val trackX = size.width - trackW
                val trackRadius = CornerRadius(trackW / 2f, trackW / 2f)
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(trackX, 0f),
                    size = Size(trackW, size.height),
                    cornerRadius = trackRadius,
                )

                val thumbW = animatedThumbWidth.toPx()
                val thumbX = size.width - thumbW
                val thumbRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
                drawRoundRect(
                    color = animatedThumbColor,
                    topLeft = Offset(thumbX, currentMetrics.thumbOffsetPx),
                    size = Size(thumbW, currentMetrics.thumbHeightPx),
                    cornerRadius = thumbRadius,
                )
            }
        }
    }
}
