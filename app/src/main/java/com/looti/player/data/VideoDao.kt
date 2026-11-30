package com.looti.player.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {
    @Query("SELECT * FROM videos ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE lastWatchedAt > 0 ORDER BY lastWatchedAt DESC")
    fun observeHistory(): Flow<List<VideoEntity>>

    @Query("SELECT * FROM videos WHERE isFavorite = 1 AND isPrivate = 0 ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<VideoEntity>>

    @Query("UPDATE videos SET isFavorite = :favorite WHERE uri = :uri AND isPrivate = 0")
    suspend fun setFavorite(uri: String, favorite: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(video: VideoEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(videos: List<VideoEntity>)

    // Imports are idempotent: existing playback progress and user-managed fields are preserved.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertImportedIfMissing(video: VideoEntity)

    @Query("""
        UPDATE videos
        SET title = :title,
            posterUrl = COALESCE(:posterUrl, posterUrl),
            mimeType = COALESCE(:mimeType, mimeType),
            isPrivate = 1
        WHERE uri = :uri
    """)
    suspend fun updateImportedMetadata(
        uri: String,
        title: String,
        posterUrl: String?,
        mimeType: String?
    )

    @Transaction
    suspend fun importAdultVideos(videos: List<VideoEntity>) {
        videos.distinctBy { it.uri }.forEach { video ->
            insertImportedIfMissing(video)
            updateImportedMetadata(video.uri, video.title, video.posterUrl, video.mimeType)
        }
    }

    @Query("UPDATE videos SET lastPositionMs = :positionMs, durationMs = :durationMs, lastWatchedAt = :watchedAt WHERE uri = :uri")
    suspend fun updateProgress(uri: String, positionMs: Long, durationMs: Long, watchedAt: Long)

    @Query("UPDATE videos SET durationMs = :durationMs WHERE uri = :uri")
    suspend fun updateDuration(uri: String, durationMs: Long)

    @Query("UPDATE videos SET category = :category WHERE uri = :uri")
    suspend fun updateCategory(uri: String, category: String)

    @Query("DELETE FROM videos WHERE uri = :uri")
    suspend fun delete(uri: String)
}
