package com.mochitube.player

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors

object ReturnDislikeClient {

    private val executor = Executors.newSingleThreadExecutor()
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, String>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 50
    }

    private fun formatCount(n: Long): String = when {
        n <= 0L -> ""
        n < 1_000L -> n.toString()
        n < 10_000L -> String.format(Locale.US, "%.1fN", n / 1_000.0).replace(".0", "")
        n < 1_000_000L -> "${n / 1_000L}N"
        n < 10_000_000L -> String.format(Locale.US, "%.1fTr", n / 1_000_000.0).replace(".0", "")
        else -> "${n / 1_000_000L}Tr"
    }

    fun fetchDislikeLabel(videoId: String, onResult: (String) -> Unit) {
        if (videoId.isBlank() || videoId.length < 6) {
            onResult("")
            return
        }
        synchronized(cacheLock) {
            cache[videoId]?.let {
                onResult(it)
                return
            }
        }
        executor.execute {
            val label = try {
                val vid = URLEncoder.encode(videoId, "UTF-8")
                val endpoint = "https://returnyoutubedislikeapi.com/votes?videoId=$vid"
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 4500
                    readTimeout = 4500
                    setRequestProperty("User-Agent", "MochiTube-Android")
                }
                val code = conn.responseCode
                if (code == HttpURLConnection.HTTP_OK) {
                    val raw = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    val count = JSONObject(raw).optLong("dislikes", -1L)
                    formatCount(count)
                } else {
                    conn.disconnect()
                    ""
                }
            } catch (_: Exception) {
                ""
            }
            synchronized(cacheLock) {
                cache[videoId] = label
            }
            onResult(label)
        }
    }
}
