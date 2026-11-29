package com.looti.player.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC")
    fun observeHistory(): Flow<List<VideoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(video: VideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(videos: List<VideoEntity>)

    @Query("UPDATE videos SET lastPositionMs = :positionMs, durationMs = :durationMs, lastWatchedAt = :watchedAt WHERE uri = :uri")
    suspend fun updateProgress(uri: String, positionMs: Long, durationMs: Long, watchedAt: Long)

    @Query("UPDATE videos SET durationMs = :durationMs WHERE uri = :uri")
    suspend fun updateDuration(uri: String, durationMs: Long)

    @Query("UPDATE videos SET category = :category WHERE uri = :uri")
    suspend fun updateCategory(uri: String, category: String)

    @Query("DELETE FROM videos WHERE uri = :uri")
    suspend fun delete(uri: String)
}
