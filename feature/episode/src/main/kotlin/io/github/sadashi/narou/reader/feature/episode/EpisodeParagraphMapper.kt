package io.github.sadashi.narou.reader.feature.episode

import io.github.sadashi.narou.reader.core.model.EpisodeDetail

internal object EpisodeParagraphMapper {

    fun buildCombinedParagraphs(episode: EpisodeDetail): List<String> = buildList {
        if (episode.prefaceParagraphs.isNotEmpty()) {
            addAll(episode.prefaceParagraphs)
            add("")
            add("―――")
            add("")
        }
        addAll(episode.bodyParagraphs)
        if (episode.afterwordParagraphs.isNotEmpty()) {
            add("")
            add("―――")
            add("")
            addAll(episode.afterwordParagraphs)
        }
    }

    fun isTextParagraph(episode: EpisodeDetail, paragraphIndex: Int): Boolean {
        val prefaceCount = episode.prefaceParagraphs.size
        val bodyCount = episode.bodyParagraphs.size
        val afterwordCount = episode.afterwordParagraphs.size

        val prefaceSeparatorStart = if (prefaceCount > 0) prefaceCount else -1
        val bodyStart = if (prefaceCount > 0) prefaceCount + 3 else 0
        val afterwordSeparatorStart = if (afterwordCount > 0) bodyStart + bodyCount else -1
        val afterwordStart = if (afterwordCount > 0) bodyStart + bodyCount + 3 else -1

        return when {
            prefaceCount > 0 && paragraphIndex in 0 until prefaceCount -> true
            prefaceSeparatorStart >= 0 && paragraphIndex in prefaceSeparatorStart until (prefaceSeparatorStart + 3) -> false
            paragraphIndex in bodyStart until (bodyStart + bodyCount) -> true
            afterwordSeparatorStart >= 0 && paragraphIndex in afterwordSeparatorStart until (afterwordSeparatorStart + 3) -> false
            afterwordCount > 0 && paragraphIndex in afterwordStart until (afterwordStart + afterwordCount) -> true
            else -> false
        }
    }

    fun horizontalItemIndexToParagraphIndex(episode: EpisodeDetail, itemIndex: Int): Int {
        val prefaceCount = episode.prefaceParagraphs.size
        val bodyCount = episode.bodyParagraphs.size
        val afterwordCount = episode.afterwordParagraphs.size

        val combinedCount = buildCombinedParagraphs(episode).size
        if (combinedCount == 0) return 0

        var cursor = 0
        var canonicalCursor = 0

        if (prefaceCount > 0) {
            if (itemIndex < cursor + prefaceCount) {
                return (itemIndex - cursor).coerceAtLeast(0)
            }
            cursor += prefaceCount
            canonicalCursor += prefaceCount

            // preface_divider -> middle line ("―――") of the 3-line separator
            if (itemIndex == cursor) {
                return canonicalCursor + 1
            }
            cursor += 1
            canonicalCursor += 3
        }

        if (itemIndex < cursor + bodyCount) {
            return canonicalCursor + (itemIndex - cursor)
        }
        cursor += bodyCount
        canonicalCursor += bodyCount

        if (afterwordCount > 0) {
            // afterword_divider -> middle line ("―――") of the 3-line separator
            if (itemIndex == cursor) {
                return canonicalCursor + 1
            }
            cursor += 1
            canonicalCursor += 3

            if (itemIndex < cursor + afterwordCount) {
                return canonicalCursor + (itemIndex - cursor)
            }
        }

        return combinedCount - 1
    }

    fun paragraphIndexToHorizontalItemIndex(episode: EpisodeDetail, paragraphIndex: Int): Int {
        val prefaceCount = episode.prefaceParagraphs.size
        val bodyCount = episode.bodyParagraphs.size
        val afterwordCount = episode.afterwordParagraphs.size

        if (paragraphIndex <= 0) return 0

        var itemCursor = 0
        var canonicalCursor = 0

        if (prefaceCount > 0) {
            if (paragraphIndex < canonicalCursor + prefaceCount) {
                return itemCursor + (paragraphIndex - canonicalCursor)
            }
            itemCursor += prefaceCount
            canonicalCursor += prefaceCount

            // Any of the 3 separator lines maps to preface_divider
            if (paragraphIndex < canonicalCursor + 3) {
                return itemCursor
            }
            itemCursor += 1
            canonicalCursor += 3
        }

        if (paragraphIndex < canonicalCursor + bodyCount) {
            return itemCursor + (paragraphIndex - canonicalCursor)
        }
        itemCursor += bodyCount
        canonicalCursor += bodyCount

        if (afterwordCount > 0) {
            // Any of the 3 separator lines maps to afterword_divider
            if (paragraphIndex < canonicalCursor + 3) {
                return itemCursor
            }
            itemCursor += 1
            canonicalCursor += 3

            if (paragraphIndex < canonicalCursor + afterwordCount) {
                return itemCursor + (paragraphIndex - canonicalCursor)
            }
            itemCursor += afterwordCount
        }

        // Clamp to the last content item (or footer if episode has no content)
        return (itemCursor - 1).coerceAtLeast(0)
    }
}
