package com.looti.player.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AdultApiVideo(
    val id: Long,
    val title: String,
    val duration: String,
    val playerUrl: String
)

object AdultApiRepository {
    private const val ENDPOINT = "https://adultembed.com/api/database/browse/?page=1&page_size=20&sort=newest"

    suspend fun fetchLatest(): List<AdultApiVideo> = withContext(Dispatchers.IO) {
        val connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 20000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "LootiPlayer/1.0")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("HTTP $status")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val results = root.optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val id = item.optLong("id", 0L)
                    if (id <= 0L) continue
                    val title = item.optString("title").takeIf { it.isNotBlank() } ?: "ویدئوی بدون عنوان"
                    val duration = item.optString("duration")
                    add(AdultApiVideo(id, title, duration, "https://adultembed.com/player/embed/$id/"))
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
