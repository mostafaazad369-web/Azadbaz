package com.looti.player.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Stores a reference to media selected through Android's document picker.
 * The media itself is not copied into the app.
 */
@Entity(
    tableName = "personal_media",
    foreignKeys = [
        ForeignKey(
            entity = ProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["profileId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["profileId"]), Index(value = ["uri", "profileId"], unique = true)]
)
data class PersonalMediaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val profileId: String,
    val title: String,
    val uri: String,
    val mimeType: String? = null,
    val category: String = "شخصی",
    val addedAt: Long = System.currentTimeMillis(),
    val lastWatchedAt: Long = 0L
)
