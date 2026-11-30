package com.looti.player.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "online_sources")
data class OnlineSourceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val url: String,
    // WEBSITE, DIRECT, RSS, JSON_API
    val type: String,
    val enabled: Boolean = true,
    val addedAt: Long = System.currentTimeMillis(),
    val lastCheckedAt: Long = 0L,
    @ColumnInfo(defaultValue = "'فیلم و سریال'") val category: String = "فیلم و سریال",
    // OFFICIAL_EMBED, WEBSITE, DIRECT, RSS, JSON_API
    @ColumnInfo(defaultValue = "'WEBSITE'") val playbackMode: String = "WEBSITE",
    @ColumnInfo(defaultValue = "0") val isBuiltIn: Boolean = false
)
