package io.github.sadashi.narou.reader.core.model

data class NovelSummary(
    val ncode: String,
    val title: String,
    val author: String,
    val genre: String,
    val novelType: NovelType,
    val lastUpdatedAt: String,
    val isCompleted: Boolean = false,
    val synopsis: String = "",
    val globalPoint: Int = 0,
    val episodeCount: Int = 0,
    val lastViewedAt: Long? = null,
)

data class SearchResult(
    val totalCount: Int,
    val novels: List<NovelSummary>,
)
