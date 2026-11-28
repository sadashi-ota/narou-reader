package io.github.sadashi.narou.reader.core.network

import io.github.sadashi.narou.reader.core.common.NarouDateNormalizer
import io.github.sadashi.narou.reader.core.common.NcodeNormalizer
import io.github.sadashi.narou.reader.core.model.AppError
import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import javax.inject.Inject

data class ParsedTocPage(
    val title: String,
    val author: String,
    val synopsis: String,
    val novelType: NovelType,
    val isCompleted: Boolean,
    val episodes: List<EpisodeSummary>,
    val nextPagePath: String?,
    val lastUpdatedAt: String,
)

data class ParsedEpisodeContent(
    val novelTitle: String,
    val author: String,
    val episodeTitle: String,
    val prefaceParagraphs: List<String>,
    val bodyParagraphs: List<String>,
    val afterwordParagraphs: List<String>,
    val lastUpdatedAt: String,
)

class NarouHtmlParser @Inject constructor() {

    fun parseTocPage(html: String, rawNcode: String): ParsedTocPage {
        val ncode = NcodeNormalizer.normalize(rawNcode)
        val doc = Jsoup.parse(html)

        val title = doc.selectFirst(".p-novel__title, .novel_title")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw AppError.Parse("小説タイトルを取得できませんでした ($ncode)")

        val author = extractAuthor(doc)
        val synopsis = extractSynopsis(doc)

        val announceText = doc.select(".c-announce, .c-announce-box, #novel_type").text()
        val hasEpisodeList = doc.select(".p-eplist__sublist, .novel_sublist2").isNotEmpty()
        val hasShortStoryBody = !hasEpisodeList &&
            doc.select(".p-novel__body, #novel_honbun").isNotEmpty()
        val isShortStory = hasShortStoryBody || announceText.contains("短編")

        val isCompleted = isShortStory ||
            announceText.contains("完結済") ||
            announceText.contains("完結しています")

        val novelType = if (isShortStory) NovelType.SHORT_STORY else NovelType.SERIALIZED

        val episodes = if (isShortStory) {
            val shortDate = extractShortStoryDate(doc)
            listOf(
                EpisodeSummary(
                    ncode = ncode,
                    episodeNumber = 1,
                    title = title,
                    chapterTitle = null,
                    lastUpdatedAt = shortDate,
                ),
            )
        } else {
            parseEpisodeList(doc, ncode)
        }

        val nextPagePath = doc.selectFirst("a.c-pager__item--next, a.novelview_pager-next")
            ?.attr("href")
            ?.takeIf { it.isNotBlank() }

        val latestEpisodeDate = episodes
            .map { it.lastUpdatedAt }
            .filter { it.isNotBlank() }
            .maxOrNull()
            .orEmpty()

        return ParsedTocPage(
            title = title,
            author = author,
            synopsis = synopsis,
            novelType = novelType,
            isCompleted = isCompleted,
            episodes = episodes,
            nextPagePath = nextPagePath,
            lastUpdatedAt = latestEpisodeDate,
        )
    }

    fun parseEpisodePage(
        html: String,
        rawNcode: String,
        episodeNumber: Int,
        isShortStory: Boolean,
    ): ParsedEpisodeContent {
        val ncode = NcodeNormalizer.normalize(rawNcode)
        val doc = Jsoup.parse(html)

        val episodeTitle = doc.selectFirst(".p-novel__title, .novel_subtitle, .novel_title")
            ?.text()
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw AppError.Parse("エピソードタイトルを取得できませんでした ($ncode #$episodeNumber)")

        val novelTitle = if (isShortStory) {
            episodeTitle
        } else {
            doc.selectFirst(".c-announce a[href*=/$ncode/], .p-novel__series a, .contents1 a.margin_l20r")
                ?.text()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: doc.title().substringBefore(" - ").trim().ifEmpty { ncode }
        }

        val author = extractAuthor(doc)

        val prefaceElement = doc.selectFirst(".p-novel__text--preface, #novel_p")
        val afterwordElement = doc.selectFirst(".p-novel__text--afterword, #novel_a")

        val bodyElements = doc.select(".p-novel__text:not(.p-novel__text--preface):not(.p-novel__text--afterword)")
            .ifEmpty { doc.select("#novel_honbun") }

        val bodyParagraphs = bodyElements.flatMap { extractLines(it) }
        if (bodyParagraphs.isEmpty()) {
            throw AppError.Parse("エピソード本文を取得できませんでした ($ncode #$episodeNumber)")
        }

        val prefaceParagraphs = prefaceElement?.let { extractLines(it) }.orEmpty()
        val afterwordParagraphs = afterwordElement?.let { extractLines(it) }.orEmpty()
        val lastUpdatedAt = extractEpisodePageDate(doc)

        return ParsedEpisodeContent(
            novelTitle = novelTitle,
            author = author,
            episodeTitle = episodeTitle,
            prefaceParagraphs = prefaceParagraphs,
            bodyParagraphs = bodyParagraphs,
            afterwordParagraphs = afterwordParagraphs,
            lastUpdatedAt = lastUpdatedAt,
        )
    }

    private fun extractAuthor(doc: Document): String {
        val raw = doc.selectFirst(".p-novel__author a, .novel_writername a")?.text()
            ?: doc.selectFirst(".p-novel__author, .novel_writername")?.text()
            ?: ""
        return raw.replace(Regex("^(作者|著者)[：:]\\s*"), "").trim()
    }

    private fun extractSynopsis(doc: Document): String {
        val summaryEl = doc.selectFirst(".p-novel__summary, #novel_ex") ?: return ""
        return extractLines(summaryEl).joinToString("\n").trim()
    }

    private fun parseEpisodeList(doc: Document, ncode: String): List<EpisodeSummary> {
        val eplistContainer = doc.selectFirst(".p-eplist, .index_box") ?: return emptyList()
        val result = mutableListOf<EpisodeSummary>()
        var currentChapter: String? = null
        var fallbackIndex = 1

        for (child in eplistContainer.children()) {
            when {
                child.hasClass("p-eplist__chapter-title") || child.hasClass("chapter_title") -> {
                    currentChapter = child.text().trim().takeIf { it.isNotEmpty() }
                }

                child.hasClass("p-eplist__sublist") || child.hasClass("novel_sublist2") -> {
                    val link = child.selectFirst("a.p-eplist__subtitle, dd.subtitle a, a") ?: continue
                    val href = link.attr("href")
                    val epNumber = extractEpisodeNumber(href) ?: fallbackIndex
                    fallbackIndex = epNumber + 1
                    val epTitle = link.text().trim()
                    val updateEl = child.selectFirst(".p-eplist__update, dt.long_update")
                    val dateStr = extractUpdateDate(updateEl)
                    result += EpisodeSummary(
                        ncode = ncode,
                        episodeNumber = epNumber,
                        title = epTitle,
                        chapterTitle = currentChapter,
                        lastUpdatedAt = dateStr,
                    )
                }
            }
        }
        return result
    }

    private fun extractEpisodeNumber(href: String): Int? {
        val match = Regex("""/(\d+)/?$""").find(href.trim()) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    private fun extractUpdateDate(updateEl: Element?): String {
        if (updateEl == null) return ""
        // Prefer revision timestamp if present (e.g. <span title="2026/11/28 12:34 改稿">)
        val revisionTitle = updateEl.selectFirst("span[title]")?.attr("title")
        val raw = if (!revisionTitle.isNullOrBlank()) revisionTitle else updateEl.ownText().ifBlank { updateEl.text() }
        return NarouDateNormalizer.normalize(raw)
    }

    private fun extractShortStoryDate(doc: Document): String {
        val dateText = doc.selectFirst(".p-novel__date, .novel_date")?.text().orEmpty()
        return NarouDateNormalizer.normalize(dateText)
    }

    private fun extractEpisodePageDate(doc: Document): String {
        val metaDate = doc.selectFirst(".p-novel__date, .novel_date, meta[name=WWWC]")?.let { el ->
            el.attr("content").ifBlank { el.text() }
        }.orEmpty()
        return NarouDateNormalizer.normalize(metaDate)
    }

    private fun extractLines(container: Element): List<String> {
        val paragraphs = container.select("p")
        if (paragraphs.isNotEmpty()) {
            return paragraphs.map { p ->
                p.text().replace("\u00A0", " ").trimEnd()
            }
        }
        // Fallback when text uses <br> directly instead of <p>
        val clone = container.clone()
        clone.select("br").after("\\n")
        return clone.text()
            .split("\\n")
            .map { it.replace("\u00A0", " ").trimEnd() }
    }
}
