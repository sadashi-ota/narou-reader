package io.github.sadashi.narou.reader.core.model

data class DownloadProgress(
    val completedCount: Int,
    val totalCount: Int,
    val currentEpisodeNumber: Int? = null,
)

data class RefreshProgress(
    val completedNovels: Int,
    val totalNovels: Int,
    val currentNovelTitle: String = "",
    val updatedEpisodesCount: Int = 0,
)

sealed class AppError(override val message: String, override val cause: Throwable? = null) :
    Exception(message, cause) {
    class Network(message: String = "通信エラーが発生しました", cause: Throwable? = null) :
        AppError(message, cause)

    class Offline(message: String = "オフラインモードがONのため通信できません", cause: Throwable? = null) :
        AppError(message, cause)

    class Parse(message: String = "データの解析に失敗しました", cause: Throwable? = null) :
        AppError(message, cause)

    class NotFound(message: String = "対象のデータが見つかりませんでした", cause: Throwable? = null) :
        AppError(message, cause)

    class Unknown(message: String = "予期しないエラーが発生しました", cause: Throwable? = null) :
        AppError(message, cause)
}
