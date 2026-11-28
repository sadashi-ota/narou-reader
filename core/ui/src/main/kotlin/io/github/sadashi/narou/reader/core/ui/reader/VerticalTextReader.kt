package io.github.sadashi.narou.reader.core.ui.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.floor

enum class GlyphStyle {
    UPRIGHT,
    ROTATED_90,
    SMALL_KANA,
    PUNCTUATION,
}

data class VerticalGlyph(
    val text: String,
    val style: GlyphStyle,
    val isHanging: Boolean = false,
)

data class VerticalPage(
    /** Ordered from rightmost column (index 0) to leftmost column. */
    val columns: List<List<VerticalGlyph>>,
)

object VerticalTextPaginator {
    private val rotatedChars = setOf(
        'ー', '―', '…', '‥', '〜', '～',
        '「', '」', '『', '』', '（', '）',
        '【', '】', '〔', '〕', '〈', '〉',
        '《', '》', '［', '］', '｛', '｝',
        '(', ')', '[', ']', '{', '}',
        '-', '=', ':', ';', '：', '；',
        '─', '━',
    )

    private val smallKanaChars = setOf(
        'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'っ', 'ゃ', 'ゅ', 'ょ', 'ゎ',
        'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ッ', 'ャ', 'ュ', 'ョ', 'ヮ', 'ヵ', 'ヶ',
    )

    private val punctuationChars = setOf('、', '。', '，', '．')

    private val lineStartProhibited = setOf(
        '、', '。', '，', '．', '」', '』', '）', '】', '〕', '〉', '》', '］', '｝',
        '！', '？', '!', '?', 'ー', 'っ', 'ゃ', 'ゅ', 'ょ', 'ッ', 'ャ', 'ュ', 'ョ', '…', '・',
    )

    fun classifyGlyph(ch: Char): GlyphStyle = when {
        ch in punctuationChars -> GlyphStyle.PUNCTUATION
        ch in smallKanaChars -> GlyphStyle.SMALL_KANA
        ch in rotatedChars || ch.code in 0x0021..0x007E -> GlyphStyle.ROTATED_90
        else -> GlyphStyle.UPRIGHT
    }

    fun paginate(
        paragraphs: List<String>,
        charsPerColumn: Int,
        columnsPerPage: Int,
    ): List<VerticalPage> {
        val safeCharsPerCol = charsPerColumn.coerceAtLeast(1)
        val safeColsPerPage = columnsPerPage.coerceAtLeast(1)

        val allColumns = mutableListOf<List<VerticalGlyph>>()

        for (paragraph in paragraphs) {
            if (paragraph.isEmpty()) {
                // Avoid placing a blank spacer column at the very start of the book
                if (allColumns.isNotEmpty()) {
                    allColumns.add(emptyList())
                }
                continue
            }

            var currentCol = mutableListOf<VerticalGlyph>()
            var index = 0
            while (index < paragraph.length) {
                val ch = paragraph[index]
                val glyph = VerticalGlyph(text = ch.toString(), style = classifyGlyph(ch))

                if (currentCol.size < safeCharsPerCol) {
                    currentCol.add(glyph)
                    index++
                } else {
                    if (ch in punctuationChars) {
                        // Hanging punctuation at the bottom of the column
                        currentCol.add(glyph.copy(isHanging = true))
                        allColumns.add(currentCol)
                        currentCol = mutableListOf()
                        index++
                    } else if (ch in lineStartProhibited && currentCol.size >= 2) {
                        // Push last glyph to next column (追い出し禁則)
                        val pushed = currentCol.removeAt(currentCol.lastIndex)
                        allColumns.add(currentCol)
                        currentCol = mutableListOf(pushed, glyph)
                        index++
                    } else {
                        allColumns.add(currentCol)
                        currentCol = mutableListOf(glyph)
                        index++
                    }
                }
            }
            if (currentCol.isNotEmpty()) {
                allColumns.add(currentCol)
            }
        }

        if (allColumns.isEmpty()) {
            return listOf(VerticalPage(emptyList()))
        }

        val pages = mutableListOf<VerticalPage>()
        var colIdx = 0
        while (colIdx < allColumns.size) {
            val end = (colIdx + safeColsPerPage).coerceAtMost(allColumns.size)
            val slice = allColumns.subList(colIdx, end)
            // Skip trailing/leading empty columns at page start
            val trimmedSlice = if (slice.all { it.isEmpty() }) emptyList() else slice
            if (trimmedSlice.isNotEmpty()) {
                pages += VerticalPage(trimmedSlice)
            }
            colIdx = end
        }

        return pages.ifEmpty { listOf(VerticalPage(emptyList())) }
    }
}

@Composable
fun VerticalTextPager(
    paragraphs: List<String>,
    hasPreviousEpisode: Boolean,
    hasNextEpisode: Boolean,
    onPreviousEpisode: () -> Unit,
    onNextEpisode: () -> Unit,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 17.sp,
) {
    val textColor = MaterialTheme.colorScheme.onBackground
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val baseTextStyle = remember(fontSize, textColor) {
        TextStyle(
            fontSize = fontSize,
            color = textColor,
        )
    }
    val glyphCache = remember(baseTextStyle) { HashMap<String, TextLayoutResult>() }

    Column(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            val fontSizePx = with(density) { fontSize.toPx() }
            val cellHeight = fontSizePx * 1.22f
            val columnStep = fontSizePx * 1.75f
            val availableWidth = with(density) { maxWidth.toPx() }
            val availableHeight = with(density) { maxHeight.toPx() }

            // Reserve space for one hanging punctuation glyph at column bottom
            val charsPerColumn = floor((availableHeight - fontSizePx * 0.6f) / cellHeight)
                .toInt()
                .coerceAtLeast(1)
            val columnsPerPage = floor(availableWidth / columnStep)
                .toInt()
                .coerceAtLeast(1)

            val pages = remember(paragraphs, charsPerColumn, columnsPerPage) {
                VerticalTextPaginator.paginate(
                    paragraphs = paragraphs,
                    charsPerColumn = charsPerColumn,
                    columnsPerPage = columnsPerPage,
                )
            }

            val pagerState = rememberPagerState(pageCount = { pages.size })

            Column(modifier = Modifier.fillMaxSize()) {
                // reverseLayout = true orders page 0 at the right and advances right -> left
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(pages.size) {
                            detectTapGestures { offset ->
                                val third = size.width / 3f
                                if (offset.x < third && pagerState.currentPage < pages.lastIndex) {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                } else if (offset.x > third * 2f && pagerState.currentPage > 0) {
                                    scope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                    }
                                }
                            }
                        },
                ) { pageIndex ->
                    val page = pages[pageIndex]
                    VerticalPageCanvas(
                        page = page,
                        fontSizePx = fontSizePx,
                        cellHeight = cellHeight,
                        columnStep = columnStep,
                        textStyle = baseTextStyle,
                        textMeasurer = textMeasurer,
                        glyphCache = glyphCache,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Bottom page indicator + episode navigation on last page
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (pagerState.currentPage == pages.lastIndex && hasNextEpisode) {
                        Button(onClick = onNextEpisode) {
                            Text("次へ")
                        }
                    } else {
                        Text(
                            text = if (pagerState.currentPage < pages.lastIndex) "← 次ページ" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = "${pagerState.currentPage + 1} / ${pages.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (pagerState.currentPage == pages.lastIndex && hasPreviousEpisode) {
                        OutlinedButton(onClick = onPreviousEpisode) {
                            Text("前へ")
                        }
                    } else {
                        Text(
                            text = if (pagerState.currentPage > 0) "前ページ →" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalPageCanvas(
    page: VerticalPage,
    fontSizePx: Float,
    cellHeight: Float,
    columnStep: Float,
    textStyle: TextStyle,
    textMeasurer: TextMeasurer,
    glyphCache: MutableMap<String, TextLayoutResult>,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val rightEdgeX = size.width - columnStep * 0.5f

        page.columns.forEachIndexed { colIndex, glyphs ->
            val colCenterX = rightEdgeX - colIndex * columnStep
            glyphs.forEachIndexed { rowIndex, glyph ->
                val layout = glyphCache.getOrPut(glyph.text) {
                    textMeasurer.measure(text = glyph.text, style = textStyle)
                }
                val glyphW = layout.size.width.toFloat()
                val glyphH = layout.size.height.toFloat()
                val cellCenterY = if (glyph.isHanging) {
                    rowIndex * cellHeight + fontSizePx * 0.4f
                } else {
                    rowIndex * cellHeight + cellHeight * 0.5f
                }

                when (glyph.style) {
                    GlyphStyle.UPRIGHT -> {
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(
                                x = colCenterX - glyphW * 0.5f,
                                y = cellCenterY - glyphH * 0.5f,
                            ),
                        )
                    }

                    GlyphStyle.SMALL_KANA -> {
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(
                                x = colCenterX - glyphW * 0.38f,
                                y = cellCenterY - glyphH * 0.58f,
                            ),
                        )
                    }

                    GlyphStyle.PUNCTUATION -> {
                        drawText(
                            textLayoutResult = layout,
                            topLeft = Offset(
                                x = colCenterX + fontSizePx * 0.1f,
                                y = cellCenterY - fontSizePx * 0.55f,
                            ),
                        )
                    }

                    GlyphStyle.ROTATED_90 -> {
                        withTransform({
                            rotate(
                                degrees = 90f,
                                pivot = Offset(colCenterX, cellCenterY),
                            )
                        }) {
                            drawText(
                                textLayoutResult = layout,
                                topLeft = Offset(
                                    x = colCenterX - glyphW * 0.5f,
                                    y = cellCenterY - glyphH * 0.5f,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}
