package com.looti.player.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "adult_library",
    indices = [Index(value = ["url"], unique = true), Index(value = ["entryType"])]
)
data class AdultLibraryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    // SOURCE_DIRECT, SOURCE_RSS, SOURCE_JSON, VIDEO
    val entryType: String,
    val category: String = "بدون دسته",
    val sourceUrl: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
    val lastSyncAt: Long = 0L,
    val posterUrl: String? = null,
    val mimeType: String? = null
)
