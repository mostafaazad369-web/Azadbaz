package com.looti.player.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "online_videos")
data class OnlineVideoEntity(
    @PrimaryKey val url: String,
    val title: String,
    val category: String = "بدون دسته",
    val sourceId: Long? = null,
    val addedAt: Long = System.currentTimeMillis()
)
