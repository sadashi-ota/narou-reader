package io.github.sadashi.narou.reader.core.model

enum class EpisodeUpdateStatus {
    LATEST,
    HAS_UPDATE,
    ONLINE_ONLY,
    OFFLINE_UNCHECKED,
}

data class EpisodeDetail(
    val ncode: String,
    val novelTitle: String,
    val author: String,
    val episodeNumber: Int,
    val totalEpisodes: Int,
    val episodeTitle: String,
    val bodyParagraphs: List<String>,
    val prefaceParagraphs: List<String> = emptyList(),
    val afterwordParagraphs: List<String> = emptyList(),
    val lastUpdatedAt: String,
    val isFromDatabase: Boolean,
    val updateStatus: EpisodeUpdateStatus,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
)
