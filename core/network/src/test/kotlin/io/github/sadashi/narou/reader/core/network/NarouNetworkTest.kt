package io.github.sadashi.narou.reader.core.network

import io.github.sadashi.narou.reader.core.common.DispatcherProvider
import io.github.sadashi.narou.reader.core.common.OfflineModeProvider
import io.github.sadashi.narou.reader.core.model.AppError
import io.github.sadashi.narou.reader.core.model.NovelType
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class NarouNetworkTest {
    private lateinit var server: MockWebServer
    private lateinit var dataSource: OkHttpNarouNetworkDataSource
    private val parser = NarouHtmlParser()

    private val testDispatchers = object : DispatcherProvider {
        override val io: CoroutineDispatcher = Dispatchers.Unconfined
        override val default: CoroutineDispatcher = Dispatchers.Unconfined
        override val main: CoroutineDispatcher = Dispatchers.Unconfined
    }

    @Before
    fun setup() {
        server = MockWebServer()
        server.start()
        val baseUrl = server.url("/").toString()
        dataSource = OkHttpNarouNetworkDataSource(
            client = OkHttpClient(),
            json = Json { ignoreUnknownKeys = true; isLenient = true },
            htmlParser = parser,
            dispatchers = testDispatchers,
            apiBaseUrl = "${baseUrl}novelapi/api/",
            webBaseUrl = baseUrl,
        )
    }

    @After
    fun teardown() {
        server.shutdown()
    }

    @Test
    fun `searchNovels parses json array response`() = runTest {
        server.enqueue(
            MockResponse().setBody(
                """
                [
                  {"allcount": 42},
                  {
                    "title": "異世界テスト冒険記",
                    "ncode": "N1234AB",
                    "writer": "テスト作者",
                    "genre": 201,
                    "noveltype": 1,
                    "end": 1,
                    "general_all_no": 15,
                    "global_point": 12345,
                    "general_lastup": "2026-11-28 08:30:12",
                    "story": "あらすじ本文"
                  }
                ]
                """.trimIndent(),
            ),
        )

        val result = dataSource.searchNovels("冒険")
        assertEquals(42, result.totalCount)
        assertEquals(1, result.novels.size)
        val novel = result.novels.first()
        assertEquals("n1234ab", novel.ncode)
        assertEquals("異世界テスト冒険記", novel.title)
        assertEquals("テスト作者", novel.author)
        assertEquals("ハイファンタジー〔ファンタジー〕", novel.genre)
        assertEquals(NovelType.SERIALIZED, novel.novelType)
        assertFalse(novel.isCompleted)
        assertEquals(15, novel.episodeCount)
        assertEquals(12345, novel.globalPoint)
        assertEquals("2026/11/28 08:30", novel.lastUpdatedAt)
    }

    @Test
    fun `fetchNovelDetail handles paginated toc and revision timestamps`() = runTest {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    path.startsWith("/novelapi/api/") -> MockResponse().setBody(
                        """
                        [
                          {"allcount": 1},
                          {
                            "title": "長編小説",
                            "ncode": "N9999ZZ",
                            "writer": "著者名",
                            "genre": 101,
                            "noveltype": 1,
                            "end": 0,
                            "general_all_no": 2,
                            "global_point": 500,
                            "general_lastup": "2026-11-28 12:00:00",
                            "story": "APIあらすじ"
                          }
                        ]
                        """.trimIndent(),
                    )
                    path == "/n9999zz/?p=2" -> MockResponse().setBody(
                        """
                        <html><body>
                        <h1 class="p-novel__title">長編小説</h1>
                        <div class="p-novel__author">作者：<a href="/user/1">著者名</a></div>
                        <div class="c-announce">完結済</div>
                        <div class="p-eplist">
                          <div class="p-eplist__sublist">
                            <a href="/n9999zz/2/" class="p-eplist__subtitle">第二話</a>
                            <div class="p-eplist__update">
                              2026/11/27 10:00
                              <span title="2026/11/28 12:00 改稿">（<u>改</u>）</span>
                            </div>
                          </div>
                        </div>
                        </body></html>
                        """.trimIndent(),
                    )
                    path == "/n9999zz/" -> MockResponse().setBody(
                        """
                        <html><body>
                        <h1 class="p-novel__title">長編小説</h1>
                        <div class="p-novel__author">作者：<a href="/user/1">著者名</a></div>
                        <div class="c-announce">完結済</div>
                        <div id="novel_ex" class="p-novel__summary">Webあらすじ<br>二行目</div>
                        <div class="p-eplist">
                          <div class="p-eplist__chapter-title">第一章</div>
                          <div class="p-eplist__sublist">
                            <a href="/n9999zz/1/" class="p-eplist__subtitle">第一話</a>
                            <div class="p-eplist__update">2026/11/26 09:00</div>
                          </div>
                        </div>
                        <div class="c-pager">
                          <a href="/n9999zz/?p=2" class="c-pager__item c-pager__item--next">次へ</a>
                        </div>
                        </body></html>
                        """.trimIndent(),
                    )
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val detail = dataSource.fetchNovelDetail("N9999ZZ")
        assertEquals("n9999zz", detail.ncode)
        assertEquals("長編小説", detail.title)
        assertEquals("著者名", detail.author)
        assertEquals("異世界〔恋愛〕", detail.genre)
        assertTrue(detail.isCompleted)
        assertEquals(NovelType.SERIALIZED, detail.novelType)
        assertEquals(2, detail.episodes.size)
        assertEquals("第一章", detail.episodes[0].chapterTitle)
        assertEquals("2026/11/26 09:00", detail.episodes[0].lastUpdatedAt)
        assertEquals("2026/11/28 12:00", detail.episodes[1].lastUpdatedAt)
        assertEquals("2026/11/28 12:00", detail.lastUpdatedAt)
        assertEquals(500, detail.globalPoint)
    }

    @Test
    fun `parseTocPage handles short story`() {
        val html = """
            <html><body>
            <h1 class="p-novel__title">短編作品</h1>
            <div class="p-novel__author">短編作者</div>
            <div class="p-novel__date">2026/11/20 15:00</div>
            <div class="p-novel__body">
              <div class="p-novel__text"><p id="L1">一行目。</p></div>
            </div>
            </body></html>
        """.trimIndent()

        val toc = parser.parseTocPage(html, "n0001aa")
        assertEquals(NovelType.SHORT_STORY, toc.novelType)
        assertTrue(toc.isCompleted)
        assertEquals(1, toc.episodes.size)
        assertEquals(1, toc.episodes.first().episodeNumber)
        assertEquals("2026/11/20 15:00", toc.episodes.first().lastUpdatedAt)
    }

    @Test
    fun `parseEpisodePage extracts preface body and afterword`() {
        val html = """
            <html>
            <head><title>作品名 - 第一話 旅立ち</title></head>
            <body>
            <div class="p-novel__title">第一話 旅立ち</div>
            <div class="p-novel__author"><a href="/u/1">作者A</a></div>
            <div class="p-novel__body">
              <div class="p-novel__text p-novel__text--preface"><p>前書きです。</p></div>
              <div class="p-novel__text"><p id="L1">本文一行目。</p><p id="L2"><br></p><p id="L3">本文三行目。</p></div>
              <div class="p-novel__text p-novel__text--afterword"><p>後書きです。</p></div>
            </div>
            </body></html>
        """.trimIndent()

        val episode = parser.parseEpisodePage(html, "n1111aa", 1, isShortStory = false)
        assertEquals("作品名", episode.novelTitle)
        assertEquals("作者A", episode.author)
        assertEquals("第一話 旅立ち", episode.episodeTitle)
        assertEquals(listOf("前書きです。"), episode.prefaceParagraphs)
        assertEquals(listOf("本文一行目。", "", "本文三行目。"), episode.bodyParagraphs)
        assertEquals(listOf("後書きです。"), episode.afterwordParagraphs)
    }

    @Test
    fun `offline mode interceptor blocks all http requests without hitting server`() = runTest {
        val baseUrl = server.url("/").toString()
        val offlineClient = OkHttpClient.Builder()
            .addInterceptor(
                OfflineModeInterceptor(
                    object : OfflineModeProvider {
                        override suspend fun isOfflineMode(): Boolean = true
                        override fun isOfflineModeBlocking(): Boolean = true
                    },
                ),
            )
            .build()
        val offlineDataSource = OkHttpNarouNetworkDataSource(
            client = offlineClient,
            json = Json { ignoreUnknownKeys = true; isLenient = true },
            htmlParser = parser,
            dispatchers = testDispatchers,
            apiBaseUrl = "${baseUrl}novelapi/api/",
            webBaseUrl = baseUrl,
        )

        val searchError = runCatching { offlineDataSource.searchNovels("転生") }.exceptionOrNull()
        val detailError = runCatching { offlineDataSource.fetchNovelDetail("n1234ab") }.exceptionOrNull()
        val episodeError = runCatching {
            offlineDataSource.fetchEpisodeContent("n1234ab", 1, NovelType.SERIALIZED)
        }.exceptionOrNull()

        assertTrue(searchError is AppError.Offline)
        assertTrue(detailError is AppError.Offline)
        assertTrue(episodeError is AppError.Offline)
        assertEquals(0, server.requestCount)
    }
}
