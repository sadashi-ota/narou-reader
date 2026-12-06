package io.github.sadashi.narou.reader.core.data

import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeDao
import io.github.sadashi.narou.reader.core.database.DownloadedEpisodeEntity
import io.github.sadashi.narou.reader.core.database.NovelDao
import io.github.sadashi.narou.reader.core.database.NovelEntity
import io.github.sadashi.narou.reader.core.database.ReadingBookmarkDao
import io.github.sadashi.narou.reader.core.database.ReadingBookmarkEntity
import io.github.sadashi.narou.reader.core.model.NovelDetail
import io.github.sadashi.narou.reader.core.model.NovelType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BookmarkRepositoryImplTest {

    @Test
    fun `saveReadingBookmark ignores unbookmarked novel and saves for bookmarked novel`() = runTest {
        val novelDao = InMemoryNovelDao()
        val episodeDao = InMemoryEpisodeDao()
        val readingBookmarkDao = InMemoryReadingBookmarkDao()
        val repo = BookmarkRepositoryImpl(novelDao, episodeDao, readingBookmarkDao)

        // Unbookmarked novel should not record a reading bookmark
        repo.saveReadingBookmark("N1234AB", episodeNumber = 2, paragraphIndex = 10, charOffset = 5)
        assertNull(repo.getReadingBookmark("n1234ab"))

        // Bookmark novel, then save reading bookmark
        repo.bookmarkNovel(
            NovelDetail(
                ncode = "N1234AB",
                title = "タイトル",
                author = "作者",
                genre = "ファンタジー",
                novelType = NovelType.SERIALIZED,
                lastUpdatedAt = "2026/12/01 10:00",
                isCompleted = false,
                synopsis = "あらすじ",
                globalPoint = 100,
                episodeCount = 5,
                episodes = emptyList(),
            ),
        )
        repo.saveReadingBookmark("N1234AB", episodeNumber = 3, paragraphIndex = 15, charOffset = 20)

        val saved = repo.getReadingBookmark("n1234ab")
        assertEquals(3, saved?.episodeNumber)
        assertEquals(15, saved?.paragraphIndex)
        assertEquals(20, saved?.charOffset)
        assertEquals(saved, repo.observeReadingBookmark("N1234AB").first())

        // Overwrite with earlier episode as well
        repo.saveReadingBookmark("n1234ab", episodeNumber = 1, paragraphIndex = 2, charOffset = 0)
        val overwritten = repo.getReadingBookmark("n1234ab")
        assertEquals(1, overwritten?.episodeNumber)
        assertEquals(2, overwritten?.paragraphIndex)
        assertEquals(0, overwritten?.charOffset)

        // Unbookmark removes reading bookmark
        repo.unbookmarkNovel("N1234AB")
        assertNull(repo.getReadingBookmark("n1234ab"))
    }
}

private class InMemoryNovelDao : NovelDao {
    private val store = MutableStateFlow<Map<String, NovelEntity>>(emptyMap())

    override fun observeAllNovels(): Flow<List<NovelEntity>> =
        store.map { it.values.toList() }

    override suspend fun getAllNovels(): List<NovelEntity> = store.value.values.toList()

    override fun observeNovel(ncode: String): Flow<NovelEntity?> = store.map { it[ncode] }

    override suspend fun getNovel(ncode: String): NovelEntity? = store.value[ncode]

    override suspend fun upsertNovel(novel: NovelEntity) {
        store.value = store.value + (novel.ncode to novel)
    }

    override suspend fun deleteNovel(ncode: String) {
        store.value = store.value - ncode
    }
}

private class InMemoryEpisodeDao : DownloadedEpisodeDao {
    private val store = MutableStateFlow<Map<Pair<String, Int>, DownloadedEpisodeEntity>>(emptyMap())

    override fun observeEpisodes(ncode: String): Flow<List<DownloadedEpisodeEntity>> =
        store.map { map -> map.values.filter { it.ncode == ncode } }

    override suspend fun getEpisodes(ncode: String): List<DownloadedEpisodeEntity> =
        store.value.values.filter { it.ncode == ncode }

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

private class InMemoryReadingBookmarkDao : ReadingBookmarkDao {
    private val store = MutableStateFlow<Map<String, ReadingBookmarkEntity>>(emptyMap())

    override fun observeReadingBookmark(ncode: String): Flow<ReadingBookmarkEntity?> =
        store.map { it[ncode] }

    override suspend fun getReadingBookmark(ncode: String): ReadingBookmarkEntity? =
        store.value[ncode]

    override suspend fun upsertReadingBookmark(bookmark: ReadingBookmarkEntity) {
        store.value = store.value + (bookmark.ncode to bookmark)
    }

    override suspend fun deleteReadingBookmark(ncode: String) {
        store.value = store.value - ncode
    }
}
