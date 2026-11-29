package com.looti.player.data

import android.util.Xml
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URL

data class FeedEntry(val title: String, val url: String)

object OnlineFeedReader {
    fun read(feedUrl: String, type: String): List<FeedEntry> {
        require(feedUrl.startsWith("https://", ignoreCase = true)) {
            "برای منابع آنلاین فقط آدرس HTTPS پذیرفته می‌شود."
        }
        val connection = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "LootiPlayer/1.0")
        }
        try {
            connection.connect()
            require(connection.responseCode in 200..299) {
                "دریافت منبع ناموفق بود: HTTP ${connection.responseCode}"
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return when (type) {
                "RSS" -> parseRss(body)
                "JSON_API" -> parseJson(body)
                else -> emptyList()
            }.distinctBy { it.url }
        } finally {
            connection.disconnect()
        }
    }

    private fun parseRss(xml: String): List<FeedEntry> {
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        parser.setInput(xml.reader())
        val entries = mutableListOf<FeedEntry>()
        var event = parser.eventType
        var inEntry = false
        var title = ""
        var link = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name.lowercase()) {
                    "item", "entry" -> { inEntry = true; title = ""; link = "" }
                    "title" -> if (inEntry) title = parser.nextText().trim()
                    "enclosure", "content" -> if (inEntry) {
                        link = parser.getAttributeValue(null, "url")
                            ?: parser.getAttributeValue("http://www.w3.org/1999/02/22-rdf-syntax-ns#", "about")
                            ?: link
                    }
                    "link" -> if (inEntry) {
                        val href = parser.getAttributeValue(null, "href")
                        val rel = parser.getAttributeValue(null, "rel")
                        val value = href ?: parser.nextTextOrEmpty()
                        if (value.isNotBlank() && (rel == null || rel == "enclosure" || link.isBlank())) link = value
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name.equals("item", true) || parser.name.equals("entry", true)) {
                    if (title.isNotBlank() && isHttpUrl(link)) entries += FeedEntry(title, link)
                    inEntry = false
                }
            }
            event = parser.next()
        }
        return entries
    }

    private fun XmlPullParser.nextTextOrEmpty(): String =
        if (eventType == XmlPullParser.START_TAG && isWhitespace == false) nextText() else ""

    private fun parseJson(body: String): List<FeedEntry> {
        val root = body.trim()
        val array = if (root.startsWith("[")) JSONArray(root) else {
            val obj = JSONObject(root)
            obj.optJSONArray("items") ?: obj.optJSONArray("videos") ?: JSONArray()
        }
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val title = item.optString("title").ifBlank { item.optString("name") }
                val url = item.optString("url").ifBlank { item.optString("link") }
                if (title.isNotBlank() && isHttpUrl(url)) add(FeedEntry(title, url))
            }
        }
    }

    private fun isHttpUrl(value: String): Boolean =
        value.startsWith("https://", true) || value.startsWith("http://", true)
}
