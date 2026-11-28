package io.github.sadashi.narou.reader.core.network

import io.github.sadashi.narou.reader.core.common.NarouDateNormalizer
import io.github.sadashi.narou.reader.core.common.NcodeNormalizer
import io.github.sadashi.narou.reader.core.model.NarouGenre
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NarouApiCountDto(
    val allcount: Int? = null,
)

@Serializable
data class NarouApiNovelDto(
    val title: String = "",
    val ncode: String = "",
    val writer: String = "",
    val genre: Int? = null,
    @SerialName("noveltype")
    val novelType: Int = 1,
    val end: Int = 0,
    @SerialName("general_all_no")
    val generalAllNo: Int = 0,
    @SerialName("global_point")
    val globalPoint: Int = 0,
    @SerialName("general_lastup")
    val generalLastUp: String = "",
    val story: String = "",
) {
    fun toDomain(): NovelSummary = NovelSummary(
        ncode = NcodeNormalizer.normalize(ncode),
        title = title,
        author = writer,
        genre = NarouGenre.labelFromCode(genre),
        novelType = NovelType.fromApiValue(novelType),
        lastUpdatedAt = NarouDateNormalizer.normalize(generalLastUp),
        isCompleted = end == 0, // Narou API: end=0 means completed (完結済), end=1 means ongoing (連載中)!
        synopsis = story,
        globalPoint = globalPoint,
        episodeCount = generalAllNo,
    )
}
