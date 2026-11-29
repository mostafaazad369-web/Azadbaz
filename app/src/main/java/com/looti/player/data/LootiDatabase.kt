package com.looti.player.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [VideoEntity::class], version = 2, exportSchema = false)
abstract class LootiDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE videos ADD COLUMN lastWatchedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile private var INSTANCE: LootiDatabase? = null

        fun getInstance(context: Context): LootiDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LootiDatabase::class.java,
                    "looti-player.db"
                ).addMigrations(MIGRATION_1_2).build().also { INSTANCE = it }
            }
    }
}
