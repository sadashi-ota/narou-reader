package io.github.sadashi.narou.reader.core.network

import io.github.sadashi.narou.reader.core.common.DispatcherProvider
import io.github.sadashi.narou.reader.core.common.NcodeNormalizer
import io.github.sadashi.narou.reader.core.model.AppError
import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.SearchResult
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton

interface NarouNetworkDataSource {
    suspend fun searchNovels(query: String, start: Int = 1, limit: Int = 20): SearchResult
    suspend fun fetchNovelSummary(ncode: String): NovelSummary?
    suspend fun fetchNovelDetail(ncode: String): NovelDetail
    suspend fun fetchEpisodeContent(
        ncode: String,
        episodeNumber: Int,
        novelType: NovelType = NovelType.SERIALIZED,
    ): ParsedEpisodeContent
}

@Singleton
class OkHttpNarouNetworkDataSource @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val htmlParser: NarouHtmlParser,
    private val dispatchers: DispatcherProvider,
    @param:Named("narouApiBaseUrl") private val apiBaseUrl: String,
    @param:Named("narouWebBaseUrl") private val webBaseUrl: String,
) : NarouNetworkDataSource {

    override suspend fun searchNovels(
        query: String,
        start: Int,
        limit: Int,
    ): SearchResult = withContext(dispatchers.io) {
        val url = apiBaseUrl.toHttpUrl().newBuilder()
            .addQueryParameter("out", "json")
            .addQueryParameter("of", API_FIELDS)
            .addQueryParameter("lim", limit.coerceIn(1, 500).toString())
            .addQueryParameter("st", start.coerceAtLeast(1).toString())
            .apply {
                if (query.isNotBlank()) {
                    addQueryParameter("word", query.trim())
                }
            }
            .build()

        val body = executeGet(url.toString())
        parseApiSearchResponse(body)
    }

    override suspend fun fetchNovelSummary(ncode: String): NovelSummary? =
        withContext(dispatchers.io) {
            val normalized = NcodeNormalizer.normalize(ncode)
            val url = apiBaseUrl.toHttpUrl().newBuilder()
                .addQueryParameter("out", "json")
                .addQueryParameter("of", API_FIELDS)
                .addQueryParameter("ncode", normalized)
                .build()

            val body = executeGet(url.toString())
            parseApiSearchResponse(body).novels.firstOrNull()
        }

    override suspend fun fetchNovelDetail(ncode: String): NovelDetail = coroutineScope {
        val normalized = NcodeNormalizer.normalize(ncode)

        // Query API metadata concurrently to enrich genre and globalPoint while scraping ncode.syosetu.com/{ncode}/
        val apiSummaryDeferred = async {
            runCatching { fetchNovelSummary(normalized) }.getOrNull()
        }

        val firstPageUrl = "${webBaseUrl.trimEnd('/')}/$normalized/"
        val firstHtml = withContext(dispatchers.io) { executeGet(firstPageUrl) }
        val firstPage = htmlParser.parseTocPage(firstHtml, normalized)

        val allEpisodes = mutableListOf<EpisodeSummary>()
        allEpisodes += firstPage.episodes

        var nextPath = firstPage.nextPagePath
        var pageCount = 1
        while (nextPath != null && pageCount < MAX_TOC_PAGES) {
            val nextUrl = resolveWebUrl(nextPath)
            val pageHtml = withContext(dispatchers.io) { executeGet(nextUrl) }
            val parsedPage = htmlParser.parseTocPage(pageHtml, normalized)
            allEpisodes += parsedPage.episodes
            nextPath = parsedPage.nextPagePath
            pageCount++
        }

        val apiSummary = apiSummaryDeferred.await()
        val latestDateFromEpisodes = allEpisodes
            .map { it.lastUpdatedAt }
            .filter { it.isNotBlank() }
            .maxOrNull()

        val lastUpdatedAt = latestDateFromEpisodes
            ?: firstPage.lastUpdatedAt.ifBlank { apiSummary?.lastUpdatedAt.orEmpty() }

        NovelDetail(
            ncode = normalized,
            title = firstPage.title,
            author = firstPage.author.ifBlank { apiSummary?.author.orEmpty() },
            genre = apiSummary?.genre ?: "未設定",
            novelType = if (firstPage.novelType == NovelType.SHORT_STORY || apiSummary?.novelType == NovelType.SHORT_STORY) {
                NovelType.SHORT_STORY
            } else {
                NovelType.SERIALIZED
            },
            lastUpdatedAt = lastUpdatedAt,
            isCompleted = firstPage.isCompleted || (apiSummary?.isCompleted == true),
            synopsis = firstPage.synopsis.ifBlank { apiSummary?.synopsis.orEmpty() },
            globalPoint = apiSummary?.globalPoint ?: 0,
            episodeCount = allEpisodes.size.coerceAtLeast(apiSummary?.episodeCount ?: 0),
            episodes = allEpisodes,
        )
    }

    override suspend fun fetchEpisodeContent(
        ncode: String,
        episodeNumber: Int,
        novelType: NovelType,
    ): ParsedEpisodeContent = withContext(dispatchers.io) {
        val normalized = NcodeNormalizer.normalize(ncode)
        val isShortStory = novelType == NovelType.SHORT_STORY
        val url = if (isShortStory) {
            "${webBaseUrl.trimEnd('/')}/$normalized/"
        } else {
            "${webBaseUrl.trimEnd('/')}/$normalized/$episodeNumber/"
        }
        val html = executeGet(url)
        htmlParser.parseEpisodePage(
            html = html,
            rawNcode = normalized,
            episodeNumber = episodeNumber,
            isShortStory = isShortStory,
        )
    }

    private fun resolveWebUrl(pathOrUrl: String): String {
        if (pathOrUrl.startsWith("http://") || pathOrUrl.startsWith("https://")) {
            return pathOrUrl
        }
        val base = webBaseUrl.trimEnd('/')
        val suffix = if (pathOrUrl.startsWith("/")) pathOrUrl else "/$pathOrUrl"
        return "$base$suffix"
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "ja,en-US;q=0.9,en;q=0.8")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.code == 404) {
                    throw AppError.NotFound("ページが見つかりませんでした ($url)")
                }
                if (!response.isSuccessful) {
                    throw AppError.Network("HTTP ${response.code}: $url")
                }
                return response.body?.string()
                    ?: throw AppError.Network("レスポンスが空でした ($url)")
            }
        } catch (e: OfflineModeException) {
            throw AppError.Offline(e.message ?: "オフラインモードがONのため通信できません", e)
        } catch (e: AppError) {
            throw e
        } catch (e: IOException) {
            throw AppError.Network("ネットワーク通信に失敗しました: ${e.message}", e)
        }
    }

    private fun parseApiSearchResponse(rawJson: String): SearchResult {
        try {
            val array = json.parseToJsonElement(rawJson).jsonArray
            if (array.isEmpty()) {
                return SearchResult(totalCount = 0, novels = emptyList())
            }
            val countObj = array.first() as? JsonObject
            val totalCount = countObj?.let {
                json.decodeFromJsonElement<NarouApiCountDto>(it).allcount
            } ?: 0

            val novels = array.drop(1).map { element ->
                json.decodeFromJsonElement<NarouApiNovelDto>(element).toDomain()
            }
            return SearchResult(totalCount = totalCount, novels = novels)
        } catch (e: Exception) {
            throw AppError.Parse("なろうAPIレスポンスの解析に失敗しました: ${e.message}", e)
        }
    }

    private companion object {
        const val API_FIELDS = "t-n-w-g-nt-e-ga-gp-gl-s"
        const val MAX_TOC_PAGES = 200
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) NarouReader/1.0"
    }
}
