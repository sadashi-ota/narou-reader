package io.github.sadashi.narou.reader.core.common

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object NcodeNormalizer {
    fun normalize(ncode: String): String = ncode.trim().lowercase()
}

object NarouDateFormatter {
    private val displayFormatter = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm", Locale.ROOT)

    fun formatEpochMillis(
        epochMillis: Long,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String = Instant.ofEpochMilli(epochMillis)
        .atZone(zoneId)
        .format(displayFormatter)
}

object NarouDateNormalizer {
    private val slashOrDashPattern = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})\s+(\d{1,2}):(\d{2})""")
    private val japanesePattern = Regex("""(\d{4})年(\d{1,2})月(\d{1,2})日\s*(\d{1,2})時(\d{2})分""")

    /**
     * Normalizes Narou API/HTML timestamps to "yyyy/MM/dd HH:mm" so DB and web timestamps
     * can be compared consistently at minute precision.
     */
    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        val match = slashOrDashPattern.find(trimmed) ?: japanesePattern.find(trimmed)
        return if (match != null) {
            val (year, month, day, hour, minute) = match.destructured
            "%04d/%02d/%02d %02d:%02d".format(
                year.toInt(),
                month.toInt(),
                day.toInt(),
                hour.toInt(),
                minute.toInt(),
            )
        } else {
            trimmed
        }
    }
}
