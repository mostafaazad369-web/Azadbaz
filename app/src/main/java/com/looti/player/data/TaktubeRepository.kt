package com.looti.player.data

import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class TaktubeVideo(
    val title: String,
    val pageUrl: String,
    val thumbnailUrl: String?
)

data class TaktubePage(
    val page: Int,
    val videos: List<TaktubeVideo>,
    val hasNextPage: Boolean
)

/**
 * Reads only Taktube's publicly accessible listing HTML.
 * It deliberately does not inspect player embeds or extract media streams.
 */
object TaktubeRepository {
    private const val HOST = "www.taktube.net"
    private const val BASE_URL = "https://$HOST"
    private const val MAX_HTML_BYTES = 5 * 1024 * 1024

    fun fetchPage(page: Int): TaktubePage {
        val safePage = page.coerceAtLeast(1)
        val pageUrl = if (safePage == 1) "$BASE_URL/" else "$BASE_URL/page/$safePage/"
        val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "LootiPlayer/1.0 (Android; public Taktube catalog)")
            setRequestProperty("Accept", "text/html,application/xhtml+xml")
        }

        try {
            val status = connection.responseCode
            if (status in 300..399) {
                error("Taktube درخواست را به آدرس دیگری هدایت کرد؛ برای امنیت، تغییرمسیر خودکار انجام نشد.")
            }
            if (status !in 200..299) {
                error("Taktube پاسخ HTTP $status برگرداند.")
            }
            val contentType = connection.contentType.orEmpty()
            if (contentType.isNotBlank() && !contentType.contains("text/html", ignoreCase = true)) {
                error("پاسخ Taktube صفحه HTML معتبر نیست.")
            }
            if (connection.contentLengthLong > MAX_HTML_BYTES) {
                error("حجم صفحه Taktube بیش از حد مجاز است.")
            }

            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.size > MAX_HTML_BYTES) error("حجم صفحه Taktube بیش از حد مجاز است.")
            val document = Jsoup.parse(String(bytes, Charsets.UTF_8), pageUrl)
            val candidates = LinkedHashMap<String, TaktubeVideo>()

            val anchors = document.select(
                "article a[href], .post a[href], .entry-title a[href], h2 a[href], h3 a[href]"
            ).ifEmpty {
                document.select("a[href]").filter { it.selectFirst("img") != null }
            }

            anchors.forEach { anchor ->
                val absoluteUrl = anchor.absUrl("href").substringBefore("#")
                if (!isTaktubePageUrl(absoluteUrl)) return@forEach

                val path = runCatching { URI(absoluteUrl).path.orEmpty().lowercase() }.getOrDefault("")
                if (path == "/" || path.startsWith("/page/") ||
                    path.startsWith("/category/") || path.startsWith("/tag/") ||
                    path.startsWith("/author/") || path.startsWith("/wp-content/")
                ) return@forEach

                val image = anchor.selectFirst("img")
                    ?: anchor.parent()?.selectFirst("img")
                    ?: anchor.parent()?.parent()?.selectFirst("img")
                val title = anchor.text().trim().ifBlank {
                    image?.attr("alt")?.trim().orEmpty()
                }
                if (title.isBlank()) return@forEach

                val thumbnail = image?.let { img ->
                    listOf("data-src", "data-lazy-src", "src")
                        .asSequence()
                        .map { attribute -> img.absUrl(attribute) }
                        .firstOrNull { candidateUrl -> isSafeHttpsUrl(candidateUrl) }
                }
                candidates.putIfAbsent(absoluteUrl, TaktubeVideo(title, absoluteUrl, thumbnail))
            }

            val nextLink = document.selectFirst("a[rel=next], a.next")
                ?: document.select("a[href]").firstOrNull {
                    it.text().trim().equals("Next", ignoreCase = true) ||
                        it.text().trim() == "صفحه بعد"
                }
            val hasNext = nextLink?.absUrl("href")?.let(::isTaktubePageUrl) == true

            return TaktubePage(
                page = safePage,
                videos = candidates.values.toList(),
                hasNextPage = hasNext
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun isTaktubePageUrl(value: String): Boolean {
        if (!isSafeHttpsUrl(value)) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        return uri.host?.lowercase() in setOf(HOST, "taktube.net")
    }

    private fun isSafeHttpsUrl(value: String): Boolean {
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        return uri.scheme.equals("https", ignoreCase = true) &&
            !uri.host.isNullOrBlank() &&
            uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443)
    }
}
