package com.looti.player.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        VideoEntity::class, CategoryEntity::class, OnlineSourceEntity::class,
        OnlineVideoEntity::class, AdultLibraryEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class LootiDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun categoryDao(): CategoryDao
    abstract fun onlineSourceDao(): OnlineSourceDao
    abstract fun adultLibraryDao(): AdultLibraryDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE videos ADD COLUMN lastWatchedAt INTEGER NOT NULL DEFAULT 0")
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE videos ADD COLUMN category TEXT NOT NULL DEFAULT 'بدون دسته'")
                database.execSQL("CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, isBuiltIn INTEGER NOT NULL DEFAULT 0, createdAt INTEGER NOT NULL)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_categories_name ON categories(name)")
                database.execSQL("CREATE TABLE IF NOT EXISTS online_sources (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, url TEXT NOT NULL, type TEXT NOT NULL, enabled INTEGER NOT NULL, addedAt INTEGER NOT NULL, lastCheckedAt INTEGER NOT NULL)")
                database.execSQL("CREATE TABLE IF NOT EXISTS online_videos (url TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, category TEXT NOT NULL, sourceId INTEGER, addedAt INTEGER NOT NULL)")
            }
        }
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("CREATE TABLE IF NOT EXISTS adult_library (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, url TEXT NOT NULL, entryType TEXT NOT NULL, category TEXT NOT NULL, sourceUrl TEXT, addedAt INTEGER NOT NULL, lastSyncAt INTEGER NOT NULL)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_adult_library_url ON adult_library(url)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_adult_library_entryType ON adult_library(entryType)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "INSERT OR IGNORE INTO adult_library (name, url, entryType, category, sourceUrl, addedAt, lastSyncAt) " +
                        "VALUES ('Taktube', 'https://www.taktube.net/', 'SOURCE_WEBSITE', 'بدون دسته', NULL, 0, 0)"
                )
            }
        }

        private val SEED_DEFAULT_WEBSITE = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.execSQL(
                    "INSERT OR IGNORE INTO adult_library (name, url, entryType, category, sourceUrl, addedAt, lastSyncAt) " +
                        "VALUES ('Taktube', 'https://www.taktube.net/', 'SOURCE_WEBSITE', 'بدون دسته', NULL, 0, 0)"
                )
            }
        }

        @Volatile private var INSTANCE: LootiDatabase? = null
        fun getInstance(context: Context): LootiDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(context.applicationContext, LootiDatabase::class.java, "looti-player.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .addCallback(SEED_DEFAULT_WEBSITE)
                    .build().also { INSTANCE = it }
            }
    }
}
