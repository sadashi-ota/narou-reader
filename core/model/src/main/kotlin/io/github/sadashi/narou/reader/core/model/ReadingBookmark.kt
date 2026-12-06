package io.github.sadashi.narou.reader.core.model

data class ReadingBookmark(
    val ncode: String,
    val episodeNumber: Int,
    val paragraphIndex: Int,
    val charOffset: Int = 0,
    val updatedAt: Long = 0L,
)
