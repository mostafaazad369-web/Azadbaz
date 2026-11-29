package com.looti.player.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

class OnlineFeedSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val dao = LootiDatabase.getInstance(applicationContext).onlineSourceDao()
        val feeds = dao.observeSources().first()
            .filter { it.enabled && (it.type == "RSS" || it.type == "JSON_API") }

        var hadErrors = false
        for (source in feeds) {
            try {
                val entries = withContext(Dispatchers.IO) {
                    OnlineFeedReader.read(source.url, source.type)
                }
                dao.upsertOnlineVideos(entries.map {
                    OnlineVideoEntity(
                        url = it.url,
                        title = it.title,
                        sourceId = source.id
                    )
                })
                dao.updateLastChecked(source.id, System.currentTimeMillis())
            } catch (_: Exception) {
                hadErrors = true
            }
        }
        return if (hadErrors && feeds.isNotEmpty()) Result.retry() else Result.success()
    }
}
