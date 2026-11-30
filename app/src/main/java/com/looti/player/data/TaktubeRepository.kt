package com.looti.player.data

import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL

data class TaktubeVideo(val title: String, val pageUrl: String, val thumbnailUrl: String?)
data class TaktubePage(val page: Int, val videos: List<TaktubeVideo>, val hasNextPage: Boolean)

object TaktubeRepository {
    private const val HOST = "www.taktube.net"
    private const val BASE = "https://$HOST"

    fun fetchPage(page: Int): TaktubePage {
        val safePage = page.coerceAtLeast(1)
        val pageUrl = if (safePage == 1) "$BASE/" else "$BASE/page/$safePage/"
        val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "LootiPlayer/1.0 (Android; Taktube public catalog)")
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("Taktube پاسخ HTTP $status برگرداند.")
            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val document = Jsoup.parse(html, connection.url.toString())
            val videos = LinkedHashMap<String, TaktubeVideo>()
            document.select("a[href]").forEach { anchor ->
                val absoluteUrl = anchor.absUrl("href").substringBefore('#')
                val uri = runCatching { URL(absoluteUrl) }.getOrNull() ?: return@forEach
                if (uri.host.lowercase() !in setOf(HOST, "taktube.net") || !uri.path.matches(Regex("/\\d{4}/\\d{2}/[^/]+/?"))) return@forEach
                val title = anchor.text().trim().ifBlank {
                    anchor.selectFirst("img[alt]")?.attr("alt")?.trim().orEmpty()
                }
                if (title.isBlank()) return@forEach
                val image = sequenceOf(
                    anchor.selectFirst("img"),
                    anchor.parent()?.selectFirst("img"),
                    anchor.parent()?.parent()?.selectFirst("img")
                ).filterNotNull().firstOrNull()
                val thumbnail = image?.let {
                    sequenceOf("data-src", "data-lazy-src", "src").map { key -> it.absUrl(key) }
                        .firstOrNull { value -> value.startsWith("https://") }
                }
                videos.putIfAbsent(absoluteUrl, TaktubeVideo(title, absoluteUrl, thumbnail))
            }
            val nextLink = document.select("a[rel=next], a.next").firstOrNull()
                ?: document.select("a").firstOrNull { it.text().trim().equals("Next", ignoreCase = true) }
            val hasNext = nextLink?.absUrl("href")?.startsWith(BASE) == true
            return TaktubePage(safePage, videos.values.toList(), hasNext)
        } finally {
            connection.disconnect()
        }
    }
}
