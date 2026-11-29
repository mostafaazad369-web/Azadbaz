package com.looti.player.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "online_sources")
data class OnlineSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    // Supported values: DIRECT, RSS, JSON_API
    val type: String,
    val enabled: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
    val lastCheckedAt: Long = 0L
)
