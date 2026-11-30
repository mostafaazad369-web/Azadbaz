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
        OnlineVideoEntity::class, AdultLibraryEntity::class,
        ProfileEntity::class, PersonalMediaEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class LootiDatabase : RoomDatabase() {
    abstract fun videoDao(): VideoDao
    abstract fun categoryDao(): CategoryDao
    abstract fun onlineSourceDao(): OnlineSourceDao
    abstract fun adultLibraryDao(): AdultLibraryDao
    abstract fun profileDao(): ProfileDao
    abstract fun personalMediaDao(): PersonalMediaDao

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

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                createProfileTables(database)
                insertDefaultAdmin(database)
            }
        }

        private fun createProfileTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS profiles (" +
                    "id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, role TEXT NOT NULL, " +
                    "pinHash TEXT, createdAt INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_profiles_role ON profiles(role)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS personal_media (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, profileId TEXT NOT NULL, " +
                    "title TEXT NOT NULL, uri TEXT NOT NULL, mimeType TEXT, category TEXT NOT NULL, " +
                    "addedAt INTEGER NOT NULL, lastWatchedAt INTEGER NOT NULL, " +
                    "FOREIGN KEY(profileId) REFERENCES profiles(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_personal_media_profileId ON personal_media(profileId)")
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_personal_media_uri_profileId ON personal_media(uri, profileId)")
        }

        private fun insertDefaultAdmin(db: SupportSQLiteDatabase) {
            db.execSQL(
                "INSERT OR IGNORE INTO profiles (id, name, role, pinHash, createdAt) " +
                    "VALUES ('local-admin', 'مدیر دستگاه', 'ADMIN', NULL, ${System.currentTimeMillis()})"
            )
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE online_sources ADD COLUMN category TEXT NOT NULL DEFAULT 'فیلم و سریال'")
                database.execSQL("ALTER TABLE online_sources ADD COLUMN playbackMode TEXT NOT NULL DEFAULT 'WEBSITE'")
                database.execSQL("ALTER TABLE online_sources ADD COLUMN isBuiltIn INTEGER NOT NULL DEFAULT 0")
                seedCatalog(database)
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE adult_library ADD COLUMN posterUrl TEXT")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE videos ADD COLUMN posterUrl TEXT")
                database.execSQL(
                    "INSERT OR IGNORE INTO videos (uri, title, addedAt, lastPositionMs, durationMs, lastWatchedAt, category, posterUrl) " +
                        "SELECT url, name, addedAt, 0, 0, 0, category, posterUrl FROM adult_library " +
                        "WHERE entryType = 'VIDEO' AND (sourceUrl = 'https://www.taktube.net' OR sourceUrl LIKE 'https://www.taktube.net/%')"
                )
                database.execSQL(
                    "DELETE FROM adult_library WHERE entryType = 'VIDEO' AND (sourceUrl = 'https://www.taktube.net' OR sourceUrl LIKE 'https://www.taktube.net/%')"
                )
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE adult_library ADD COLUMN mimeType TEXT")
                database.execSQL("ALTER TABLE videos ADD COLUMN mimeType TEXT")
            }
        }

        private fun seedCatalog(db: SupportSQLiteDatabase) {
            val sources = listOf(
                Triple("فیلیمو", "https://www.filimo.com/", "فیلم و سریال ایرانی"),
                Triple("نماوا", "https://www.namava.ir/", "فیلم و سریال ایرانی"),
                Triple("فیلم‌نت", "https://filmnet.ir/", "فیلم و سریال ایرانی"),
                Triple("شیدا", "https://sheyda.com/", "فیلم و سریال ایرانی"),
                Triple("هاشور", "https://hashure.com/", "مستند و مستقل"),
                Triple("تلوبیون", "https://telewebion.com/", "برنامه و آرشیو تلویزیون"),
                Triple("پارسیموندو", "https://parsimondo.de/fa/", "فیلم و سریال ایرانی")
            )
            sources.forEach { (name, url, category) ->
                db.execSQL(
                    "INSERT INTO online_sources (name, url, type, enabled, addedAt, lastCheckedAt, category, playbackMode, isBuiltIn) " +
                        "SELECT ?, ?, 'WEBSITE', 1, ?, 0, ?, 'WEBSITE', 1 " +
                        "WHERE NOT EXISTS (SELECT 1 FROM online_sources WHERE url = ?)",
                    arrayOf<Any>(name, url, System.currentTimeMillis(), category, url)
                )
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE videos ADD COLUMN isPrivate INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE videos ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val SEED_DEFAULT_DATA = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                db.execSQL(
                    "INSERT OR IGNORE INTO adult_library (name, url, entryType, category, sourceUrl, addedAt, lastSyncAt) " +
                        "VALUES ('Taktube', 'https://www.taktube.net/', 'SOURCE_WEBSITE', 'بدون دسته', NULL, 0, 0)"
                )
                createProfileTables(db)
                insertDefaultAdmin(db)
                seedCatalog(db)
            }
        }

        @Volatile private var INSTANCE: LootiDatabase? = null
        fun getInstance(context: Context): LootiDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(context.applicationContext, LootiDatabase::class.java, "looti-player.db")
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12)
                    .addCallback(SEED_DEFAULT_DATA)
                    .build().also { INSTANCE = it }
            }
    }
}
