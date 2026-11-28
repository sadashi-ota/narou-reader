package io.github.sadashi.narou.reader.core.model

object NarouGenre {
    private val genreMap = mapOf(
        101 to "異世界〔恋愛〕",
        102 to "現実世界〔恋愛〕",
        201 to "ハイファンタジー〔ファンタジー〕",
        202 to "ローファンタジー〔ファンタジー〕",
        301 to "純文学〔文芸〕",
        302 to "ヒューマンドラマ〔文芸〕",
        303 to "歴史〔文芸〕",
        304 to "推理〔文芸〕",
        305 to "ホラー〔文芸〕",
        306 to "アクション〔文芸〕",
        307 to "コメディー〔文芸〕",
        401 to "VRゲーム〔SF〕",
        402 to "宇宙〔SF〕",
        403 to "空想科学〔SF〕",
        404 to "パニック〔SF〕",
        9901 to "童話〔その他〕",
        9902 to "詩〔その他〕",
        9903 to "エッセイ〔その他〕",
        9904 to "リプレイ〔その他〕",
        9999 to "その他〔その他〕",
        9801 to "ノンジャンル〔ノンジャンル〕",
    )

    fun labelFromCode(code: Int?): String =
        code?.let { genreMap[it] } ?: "未設定"
}
