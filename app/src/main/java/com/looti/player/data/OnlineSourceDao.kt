package com.looti.player.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OnlineSourceDao {
    @Query("SELECT * FROM online_sources ORDER BY addedAt DESC")
    fun observeSources(): Flow<List<OnlineSourceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSource(source: OnlineSourceEntity): Long

    @Query("DELETE FROM online_sources WHERE id = :id")
    suspend fun deleteSource(id: Long)

    @Query("UPDATE online_sources SET lastCheckedAt = :checkedAt WHERE id = :id")
    suspend fun updateLastChecked(id: Long, checkedAt: Long)

    @Query("SELECT * FROM online_videos ORDER BY addedAt DESC")
    fun observeOnlineVideos(): Flow<List<OnlineVideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOnlineVideo(video: OnlineVideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOnlineVideos(videos: List<OnlineVideoEntity>)

    @Query("DELETE FROM online_videos WHERE url = :url")
    suspend fun deleteOnlineVideo(url: String)
}
