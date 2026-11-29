package com.looti.player.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AdultLibraryDao {
    @Query("SELECT * FROM adult_library WHERE entryType != 'VIDEO' ORDER BY addedAt DESC")
    fun observeSources(): Flow<List<AdultLibraryEntity>>

    @Query("SELECT * FROM adult_library WHERE entryType = 'VIDEO' ORDER BY addedAt DESC")
    fun observeVideos(): Flow<List<AdultLibraryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: AdultLibraryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<AdultLibraryEntity>)

    @Query("UPDATE adult_library SET lastSyncAt = :time WHERE id = :id")
    suspend fun updateLastSync(id: Long, time: Long)

    @Query("UPDATE adult_library SET category = :category WHERE id = :id")
    suspend fun updateCategory(id: Long, category: String)

    @Query("DELETE FROM adult_library WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM adult_library WHERE sourceUrl = :url")
    suspend fun deleteVideosForSource(url: String)
}
