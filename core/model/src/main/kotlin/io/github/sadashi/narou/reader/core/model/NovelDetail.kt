package io.github.sadashi.narou.reader.core.model

data class EpisodeSummary(
    val ncode: String,
    val episodeNumber: Int,
    val title: String,
    val chapterTitle: String? = null,
    val lastUpdatedAt: String,
    val isDownloaded: Boolean = false,
    val hasUpdate: Boolean = false,
)

data class NovelDetail(
    val ncode: String,
    val title: String,
    val author: String,
    val genre: String,
    val novelType: NovelType,
    val lastUpdatedAt: String,
    val isCompleted: Boolean,
    val synopsis: String,
    val globalPoint: Int,
    val episodeCount: Int,
    val episodes: List<EpisodeSummary>,
    val isBookmarked: Boolean = false,
    val downloadedEpisodeCount: Int = 0,
)
