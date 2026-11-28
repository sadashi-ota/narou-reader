package io.github.sadashi.narou.reader.core.model

enum class NovelType(val label: String, val apiValue: Int) {
    SERIALIZED("連載", 1),
    SHORT_STORY("短編", 2);

    companion object {
        fun fromApiValue(value: Int): NovelType =
            entries.firstOrNull { it.apiValue == value } ?: SERIALIZED
    }
}
