package io.github.sadashi.narou.reader.core.database

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NovelDao {
    @Query("SELECT * FROM novels ORDER BY bookmarkedAt DESC")
    fun observeAllNovels(): Flow<List<NovelEntity>>

    @Query("SELECT * FROM novels ORDER BY bookmarkedAt DESC")
    suspend fun getAllNovels(): List<NovelEntity>

    @Query("SELECT * FROM novels WHERE ncode = :ncode")
    fun observeNovel(ncode: String): Flow<NovelEntity?>

    @Query("SELECT * FROM novels WHERE ncode = :ncode")
    suspend fun getNovel(ncode: String): NovelEntity?

    @Upsert
    suspend fun upsertNovel(novel: NovelEntity)

    @Query("DELETE FROM novels WHERE ncode = :ncode")
    suspend fun deleteNovel(ncode: String)
}

@Dao
interface DownloadedEpisodeDao {
    @Query("SELECT * FROM downloaded_episodes WHERE ncode = :ncode ORDER BY episodeNumber ASC")
    fun observeEpisodes(ncode: String): Flow<List<DownloadedEpisodeEntity>>

    @Query("SELECT * FROM downloaded_episodes WHERE ncode = :ncode ORDER BY episodeNumber ASC")
    suspend fun getEpisodes(ncode: String): List<DownloadedEpisodeEntity>

    @Query("SELECT * FROM downloaded_episodes WHERE ncode = :ncode AND episodeNumber = :episodeNumber")
    suspend fun getEpisode(ncode: String, episodeNumber: Int): DownloadedEpisodeEntity?

    @Query("SELECT COUNT(*) FROM downloaded_episodes WHERE ncode = :ncode")
    fun observeDownloadedCount(ncode: String): Flow<Int>

    @Upsert
    suspend fun upsertEpisode(episode: DownloadedEpisodeEntity)

    @Upsert
    suspend fun upsertEpisodes(episodes: List<DownloadedEpisodeEntity>)

    @Query("DELETE FROM downloaded_episodes WHERE ncode = :ncode AND episodeNumber = :episodeNumber")
    suspend fun deleteEpisode(ncode: String, episodeNumber: Int)

    @Query("DELETE FROM downloaded_episodes WHERE ncode = :ncode")
    suspend fun deleteAllEpisodes(ncode: String)
}
