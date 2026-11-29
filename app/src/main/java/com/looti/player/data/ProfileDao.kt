package com.looti.player.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY CASE role WHEN 'ADMIN' THEN 0 ELSE 1 END, createdAt ASC")
    fun observeProfiles(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles WHERE id = :profileId LIMIT 1")
    suspend fun getProfile(profileId: String): ProfileEntity?

    @Query("SELECT * FROM profiles WHERE role = 'ADMIN' LIMIT 1")
    suspend fun getAdminProfile(): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(profile: ProfileEntity)

    @Query("UPDATE profiles SET name = :name WHERE id = :profileId AND role = 'USER'")
    suspend fun renameUserProfile(profileId: String, name: String): Int

    @Query("UPDATE profiles SET pinHash = :pinHash WHERE id = :profileId")
    suspend fun updatePinHash(profileId: String, pinHash: String?)

    @Query("DELETE FROM profiles WHERE id = :profileId AND role = 'USER'")
    suspend fun deleteUserProfile(profileId: String): Int

    @Query("SELECT COUNT(*) FROM profiles WHERE role = 'USER'")
    suspend fun countUserProfiles(): Int
}

@Dao
interface PersonalMediaDao {
    @Query("SELECT * FROM personal_media WHERE profileId = :profileId ORDER BY addedAt DESC")
    fun observeForProfile(profileId: String): Flow<List<PersonalMediaEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(media: PersonalMediaEntity): Long

    @Query("UPDATE personal_media SET category = :category WHERE id = :mediaId AND profileId = :profileId")
    suspend fun updateCategory(profileId: String, mediaId: Long, category: String): Int

    @Query("UPDATE personal_media SET lastWatchedAt = :watchedAt WHERE id = :mediaId AND profileId = :profileId")
    suspend fun updateLastWatched(profileId: String, mediaId: Long, watchedAt: Long): Int

    @Query("DELETE FROM personal_media WHERE id = :mediaId AND profileId = :profileId")
    suspend fun delete(profileId: String, mediaId: Long): Int

    @Query("DELETE FROM personal_media WHERE profileId = :profileId")
    suspend fun deleteForProfile(profileId: String): Int
}
