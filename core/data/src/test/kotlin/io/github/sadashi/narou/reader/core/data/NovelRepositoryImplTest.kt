package io.github.sadashi.narou.reader.core.data

import io.github.sadashi.narou.reader.core.common.NetworkMonitor
import io.github.sadashi.narou.reader.core.common.OfflineModeProvider
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeDao
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeEntity
import io.github.sadashi.narou.reader.core.database.NovelDao
import io.github.sadashi.narou.reader.core.database.NovelEntity
import io.github.sadashi.narou.reader.core.model.AppError
import io.github.sadashi.narou.reader.core.model.EpisodeSummary
import io.github.sadashi.narou.reader.core.model.EpisodeUpdateStatus
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelSummary
import io.github.sadashi.narou.reader.core.model.NovelType
import io.github.sadashi.narou.reader.core.model.SearchResult
import io.github.sadashi.narou.reader.core.network.NarouNetworkDataSource
import io.github.sadashi.narou.reader.core.network.ParsedEpisodeContent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelRepositoryImplTest {

    @Test
    fun `refreshAllDownloadedNovels updates only changed episodes and novel metadata`() = runTest {
        val novelDao = FakeNovelDao()
        val episodeDao = FakeEpisodeDao()
        val network = FakeNetworkDataSource()
        val repo = NovelRepositoryImpl(
            networkDataSource = network,
            novelDao = novelDao,
            episodeDao = episodeDao,
            networkMonitor = FakeNetworkMonitor(online = true, wifi = true),
            offlineModeProvider = FakeOfflineModeProvider(offline = false),
        )

        novelDao.upsertNovel(
            NovelEntity(
                ncode = "n1000aa",
                title = "テスト作品",
                author = "作者",
                genre = "異世界〔恋愛〕",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/11/20 10:00",
                isCompleted = false,
                synopsis = "old",
                globalPoint = 10,
                episodeCount = 2,
                bookmarkedAt = 1L,
                lastViewedAt = 42L,
            ),
        )
        episodeDao.upsertEpisodes(
            listOf(
                DownloadedEpisodeEntity("n1000aa", 1, "第1話", null, "old1", "", "", "2026/11/19 10:00", 1L),
                DownloadedEpisodeEntity("n1000aa", 2, "第2話", null, "old2", "", "", "2026/11/20 10:00", 1L),
            ),
        )

        network.novelDetail = NovelDetail(
            ncode = "n1000aa",
            title = "テスト作品",
            author = "作者",
            genre = "異世界〔恋愛〕",
            novelType = NovelType.SERIALIZED,
            lastUpdatedAt = "2026/11/28 12:00",
            isCompleted = true,
            synopsis = "new",
            globalPoint = 50,
            episodeCount = 2,
            episodes = listOf(
                EpisodeSummary("n1000aa", 1, "第1話", null, "2026/11/19 10:00"), // unchanged
                EpisodeSummary("n1000aa", 2, "第2話改", null, "2026/11/28 12:00"), // changed
            ),
        )
        network.episodeContents[2] = ParsedEpisodeContent(
            novelTitle = "テスト作品",
            author = "作者",
            episodeTitle = "第2話改",
            prefaceParagraphs = emptyList(),
            bodyParagraphs = listOf("更新本文"),
            afterwordParagraphs = emptyList(),
            lastUpdatedAt = "2026/11/28 12:00",
        )

        val progressEvents = repo.refreshAllDownloadedNovels().toList()
        assertEquals(listOf(2), network.fetchedEpisodes)
        assertEquals("更新本文", episodeDao.getEpisode("n1000aa", 2)?.bodyLines)
        assertEquals("old1", episodeDao.getEpisode("n1000aa", 1)?.bodyLines)
        assertEquals("2026/11/28 12:00", novelDao.getNovel("n1000aa")?.lastUpdatedAt)
        assertTrue(novelDao.getNovel("n1000aa")?.isCompleted == true)
        assertEquals(42L, novelDao.getNovel("n1000aa")?.lastViewedAt)
        assertEquals(1, progressEvents.last().updatedEpisodesCount)
    }

    @Test
    fun `getEpisode reads from DB and reports HAS_UPDATE when web timestamp differs`() = runTest {
        val novelDao = FakeNovelDao()
        val episodeDao = FakeEpisodeDao()
        val network = FakeNetworkDataSource()
        val repo = NovelRepositoryImpl(
            networkDataSource = network,
            novelDao = novelDao,
            episodeDao = episodeDao,
            networkMonitor = FakeNetworkMonitor(online = true, wifi = true),
            offlineModeProvider = FakeOfflineModeProvider(offline = false),
        )

        novelDao.upsertNovel(
            NovelEntity(
                ncode = "n1000aa",
                title = "テスト作品",
                author = "作者",
                genre = "ファンタジー",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/11/20 10:00",
                isCompleted = false,
                synopsis = "",
                globalPoint = 1,
                episodeCount = 2,
                bookmarkedAt = 1L,
                lastViewedAt = 42L,
            ),
        )
        episodeDao.upsertEpisode(
            DownloadedEpisodeEntity("n1000aa", 1, "第1話", null, "DB本文", "", "", "2026/11/19 10:00", 1L),
        )
        network.novelDetail = NovelDetail(
            ncode = "n1000aa",
            title = "テスト作品",
            author = "作者",
            genre = "ファンタジー",
            novelType = NovelType.SERIALIZED,
            lastUpdatedAt = "2026/11/28 10:00",
            isCompleted = false,
            synopsis = "",
            globalPoint = 1,
            episodeCount = 2,
            episodes = listOf(
                EpisodeSummary("n1000aa", 1, "第1話", null, "2026/11/28 10:00"),
                EpisodeSummary("n1000aa", 2, "第2話", null, "2026/11/28 10:00"),
            ),
        )

        val ep = repo.getEpisode("n1000aa", 1)
        assertTrue(ep.isFromDatabase)
        assertEquals(listOf("DB本文"), ep.bodyParagraphs)
        assertEquals(EpisodeUpdateStatus.HAS_UPDATE, ep.updateStatus)
        assertTrue(ep.hasNext)
    }

    @Test
    fun `offline mode performs zero network calls across all repository operations`() = runTest {
        val novelDao = FakeNovelDao()
        val episodeDao = FakeEpisodeDao()
        val network = StrictNoNetworkDataSource()
        val repo = NovelRepositoryImpl(
            networkDataSource = network,
            novelDao = novelDao,
            episodeDao = episodeDao,
            networkMonitor = FakeNetworkMonitor(online = true, wifi = true),
            offlineModeProvider = FakeOfflineModeProvider(offline = true),
        )

        novelDao.upsertNovel(
            NovelEntity(
                ncode = "n1000aa",
                title = "オフライン作品",
                author = "作者",
                genre = "ファンタジー",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/11/20 10:00",
                isCompleted = false,
                synopsis = "あらすじ",
                globalPoint = 10,
                episodeCount = 3,
                bookmarkedAt = 1L,
                lastViewedAt = 10L,
            ),
        )
        episodeDao.upsertEpisode(
            DownloadedEpisodeEntity("n1000aa", 1, "第1話", null, "保存済み本文", "", "", "2026/11/19 10:00", 1L),
        )

        val detail = repo.getNovelDetail("n1000aa")
        assertEquals("オフライン作品", detail.title)
        assertEquals(1, detail.episodes.size)

        val ep1 = repo.getEpisode("n1000aa", 1)
        assertTrue(ep1.isFromDatabase)
        assertEquals(EpisodeUpdateStatus.OFFLINE_UNCHECKED, ep1.updateStatus)
        assertEquals(listOf("保存済み本文"), ep1.bodyParagraphs)

        assertTrue(runCatching { repo.searchNovels("転生") }.exceptionOrNull() is AppError.Offline)
        assertTrue(runCatching { repo.getNovelDetail("n9999zz") }.exceptionOrNull() is AppError.Offline)
        assertTrue(runCatching { repo.getEpisode("n1000aa", 2) }.exceptionOrNull() is AppError.Offline)
        assertTrue(runCatching { repo.downloadEpisodes("n1000aa", listOf(2)).toList() }.exceptionOrNull() is AppError.Offline)
        assertTrue(runCatching { repo.updateEpisodeFromWeb("n1000aa", 1) }.exceptionOrNull() is AppError.Offline)
        assertTrue(runCatching { repo.refreshAllDownloadedNovels().toList() }.exceptionOrNull() is AppError.Offline)
        assertEquals(0, network.callCount)
    }
}

private class FakeOfflineModeProvider(
    private val offline: Boolean,
) : OfflineModeProvider {
    override suspend fun isOfflineMode(): Boolean = offline
    override fun isOfflineModeBlocking(): Boolean = offline
}

private class StrictNoNetworkDataSource : NarouNetworkDataSource {
    var callCount = 0

    override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult {
        callCount++
        error("Network must not be called in offline mode")
    }

    override suspend fun fetchNovelSummary(ncode: String): NovelSummary? {
        callCount++
        error("Network must not be called in offline mode")
    }

    override suspend fun fetchNovelDetail(ncode: String): NovelDetail {
        callCount++
        error("Network must not be called in offline mode")
    }

    override suspend fun fetchEpisodeContent(
        ncode: String,
        episodeNumber: Int,
        novelType: NovelType,
    ): ParsedEpisodeContent {
        callCount++
        error("Network must not be called in offline mode")
    }
}

private class FakeNetworkMonitor(
    private val online: Boolean,
    private val wifi: Boolean,
) : NetworkMonitor {
    override fun isWifiConnected(): Boolean = wifi
    override fun isOnline(): Boolean = online
}

private class FakeNovelDao : NovelDao {
    private val store = MutableStateFlow<Map<String, NovelEntity>>(emptyMap())

    override fun observeAllNovels(): Flow<List<NovelEntity>> =
        store.map { map ->
            map.values.sortedWith(
                compareByDescending<NovelEntity> { it.lastViewedAt }
                    .thenByDescending { it.bookmarkedAt },
            )
        }

    override suspend fun getAllNovels(): List<NovelEntity> =
        store.value.values.sortedWith(
            compareByDescending<NovelEntity> { it.lastViewedAt }
                .thenByDescending { it.bookmarkedAt },
        )

    override fun observeNovel(ncode: String): Flow<NovelEntity?> = store.map { it[ncode] }
    override suspend fun getNovel(ncode: String): NovelEntity? = store.value[ncode]

    override suspend fun upsertNovel(novel: NovelEntity) {
        store.value = store.value + (novel.ncode to novel)
    }

    override suspend fun updateLastViewedAt(ncode: String, lastViewedAt: Long) {
        val existing = store.value[ncode] ?: return
        store.value = store.value + (ncode to existing.copy(lastViewedAt = lastViewedAt))
    }

    override suspend fun deleteNovel(ncode: String) {
        store.value = store.value - ncode
    }
}

private class FakeEpisodeDao : DownloadedEpisodeDao {
    private val store = MutableStateFlow<Map<Pair<String, Int>, DownloadedEpisodeEntity>>(emptyMap())

    override fun observeEpisodes(ncode: String): Flow<List<DownloadedEpisodeEntity>> =
        store.map { map -> map.values.filter { it.ncode == ncode }.sortedBy { it.episodeNumber } }

    override suspend fun getEpisodes(ncode: String): List<DownloadedEpisodeEntity> =
        store.value.values.filter { it.ncode == ncode }.sortedBy { it.episodeNumber }

    override suspend fun getEpisode(ncode: String, episodeNumber: Int): DownloadedEpisodeEntity? =
        store.value[ncode to episodeNumber]

    override fun observeDownloadedCount(ncode: String): Flow<Int> =
        observeEpisodes(ncode).map { it.size }

    override suspend fun upsertEpisode(episode: DownloadedEpisodeEntity) {
        store.value = store.value + ((episode.ncode to episode.episodeNumber) to episode)
    }

    override suspend fun upsertEpisodes(episodes: List<DownloadedEpisodeEntity>) {
        store.value = store.value + episodes.associateBy { it.ncode to it.episodeNumber }
    }

    override suspend fun deleteEpisode(ncode: String, episodeNumber: Int) {
        store.value = store.value - (ncode to episodeNumber)
    }

    override suspend fun deleteAllEpisodes(ncode: String) {
        store.value = store.value.filterKeys { it.first != ncode }
    }
}

private class FakeNetworkDataSource : NarouNetworkDataSource {
    lateinit var novelDetail: NovelDetail
    val episodeContents = mutableMapOf<Int, ParsedEpisodeContent>()
    val fetchedEpisodes = mutableListOf<Int>()

    override suspend fun searchNovels(query: String, start: Int, limit: Int): SearchResult =
        SearchResult(0, emptyList())

    override suspend fun fetchNovelSummary(ncode: String): NovelSummary? = null

    override suspend fun fetchNovelDetail(ncode: String): NovelDetail = novelDetail

    override suspend fun fetchEpisodeContent(
        ncode: String,
        episodeNumber: Int,
        novelType: NovelType,
    ): ParsedEpisodeContent {
        fetchedEpisodes += episodeNumber
        return episodeContents.getValue(episodeNumber)
    }
}
