package com.looti.player.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class OnlineFeedSyncWorker(appContext: Context, workerParams: WorkerParameters) :
    CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val database = LootiDatabase.getInstance(applicationContext)
        val regularDao = database.onlineSourceDao()
        val adultDao = database.adultLibraryDao()
        var hadErrors = false

        val regularFeeds = regularDao.observeSources().first()
            .filter { it.enabled && (it.type == "RSS" || it.type == "JSON_API") }
        for (source in regularFeeds) {
            try {
                val entries = withContext(Dispatchers.IO) { OnlineFeedReader.read(source.url, source.type) }
                regularDao.upsertOnlineVideos(entries.map {
                    OnlineVideoEntity(url = it.url, title = it.title, sourceId = source.id)
                })
                regularDao.updateLastChecked(source.id, System.currentTimeMillis())
            } catch (_: Exception) { hadErrors = true }
        }

        val adultFeeds = adultDao.observeSources().first()
            .filter { it.entryType == "SOURCE_RSS" || it.entryType == "SOURCE_JSON" }
        for (source in adultFeeds) {
            try {
                val type = if (source.entryType == "SOURCE_RSS") "RSS" else "JSON_API"
                val entries = withContext(Dispatchers.IO) { OnlineFeedReader.read(source.url, type) }
                adultDao.upsertAll(entries.map {
                    AdultLibraryEntity(
                        name = it.title,
                        url = it.url,
                        entryType = "VIDEO",
                        category = guessAdultCategory(it.title),
                        sourceUrl = source.url
                    )
                })
                adultDao.updateLastSync(source.id, System.currentTimeMillis())
            } catch (_: Exception) { hadErrors = true }
        }
        return if (hadErrors) Result.retry() else Result.success()
    }

    private fun guessAdultCategory(title: String): String {
        val value = title.lowercase()
        return when {
            listOf("movie", "film", "فیلم").any { value.contains(it) } -> "فیلم"
            listOf("series", "episode", "سریال", "قسمت").any { value.contains(it) } -> "سریال"
            listOf("clip", "short", "کلیپ").any { value.contains(it) } -> "کلیپ"
            else -> "بدون دسته"
        }
    }
}
