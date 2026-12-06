package io.github.sadashi.narou.reader.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.sadashi.narou.reader.core.model.NovelType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NarouDatabaseTest {
    private lateinit var database: NarouDatabase
    private lateinit var novelDao: NovelDao
    private lateinit var episodeDao: DownloadedEpisodeDao
    private lateinit var readingBookmarkDao: ReadingBookmarkDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, NarouDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        novelDao = database.novelDao()
        episodeDao = database.downloadedEpisodeDao()
        readingBookmarkDao = database.readingBookmarkDao()
    }

    @After
    fun teardown() {
        database.close()
    }

    @Test
    fun `deleting bookmarked novel cascades to downloaded episodes`() = runTest {
        val novel = NovelEntity(
            ncode = "n1234ab",
            title = "テスト小説",
            author = "作者",
            genre = "ハイファンタジー〔ファンタジー〕",
            novelType = NovelType.SERIALIZED,
            lastUpdatedAt = "2026/11/28 10:00",
            isCompleted = false,
            synopsis = "あらすじ",
            globalPoint = 1000,
            episodeCount = 2,
            bookmarkedAt = 100L,
        )
        novelDao.upsertNovel(novel)

        val ep1 = DownloadedEpisodeEntity(
            ncode = "n1234ab",
            episodeNumber = 1,
            title = "第一話",
            chapterTitle = null,
            bodyLines = "本文1\n本文2",
            prefaceLines = "",
            afterwordLines = "",
            lastUpdatedAt = "2026/11/28 10:00",
            downloadedAt = 200L,
        )
        episodeDao.upsertEpisode(ep1)
        assertEquals(1, episodeDao.getEpisodes("n1234ab").size)

        novelDao.deleteNovel("n1234ab")

        assertNull(novelDao.getNovel("n1234ab"))
        assertEquals(0, episodeDao.getEpisodes("n1234ab").size)
        assertEquals(0, episodeDao.observeDownloadedCount("n1234ab").first())
    }

    @Test
    fun `deleting bookmarked novel cascades to reading bookmark while upserting novel preserves it`() = runTest {
        val novel = NovelEntity(
            ncode = "n1234ab",
            title = "テスト小説",
            author = "作者",
            genre = "ハイファンタジー〔ファンタジー〕",
            novelType = NovelType.SERIALIZED,
            lastUpdatedAt = "2026/11/28 10:00",
            isCompleted = false,
            synopsis = "あらすじ",
            globalPoint = 1000,
            episodeCount = 5,
            bookmarkedAt = 100L,
        )
        novelDao.upsertNovel(novel)

        val bookmark = ReadingBookmarkEntity(
            ncode = "n1234ab",
            episodeNumber = 3,
            paragraphIndex = 12,
            charOffset = 45,
            updatedAt = 500L,
        )
        readingBookmarkDao.upsertReadingBookmark(bookmark)
        assertEquals(bookmark, readingBookmarkDao.getReadingBookmark("n1234ab"))
        assertEquals(bookmark, readingBookmarkDao.observeReadingBookmark("n1234ab").first())

        // Upserting novel metadata should preserve existing reading bookmark
        novelDao.upsertNovel(novel.copy(episodeCount = 6))
        assertEquals(bookmark, readingBookmarkDao.getReadingBookmark("n1234ab"))

        // Deleting novel should cascade to delete reading bookmark
        novelDao.deleteNovel("n1234ab")
        assertNull(readingBookmarkDao.getReadingBookmark("n1234ab"))
        assertNull(readingBookmarkDao.observeReadingBookmark("n1234ab").first())
    }
}
