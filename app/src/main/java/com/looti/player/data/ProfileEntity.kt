package com.looti.player.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A profile is local to this installation. ADMIN is the single device administrator;
 * USER profiles have access only to their own personal media records.
 */
@Entity(
    tableName = "profiles",
    indices = [Index(value = ["role"])]
)
data class ProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val role: String = ROLE_USER,
    /** PBKDF2 encoded PIN hash; null means this profile has no separate PIN. */
    val pinHash: String? = null,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val ROLE_ADMIN = "ADMIN"
        const val ROLE_USER = "USER"
    }
}
