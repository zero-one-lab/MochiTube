package com.mochitube.player

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Executors

object ReturnDislikeClient {

    data class VoteCounts(val likes: String, val dislikes: String)

    private val executor = Executors.newSingleThreadExecutor()
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, VoteCounts>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, VoteCounts>?): Boolean = size > 50
    }

    private fun formatCount(n: Long): String = when {
        n <= 0L -> ""
        n < 1_000L -> n.toString()
        n < 10_000L -> String.format(Locale.US, "%.1fN", n / 1_000.0).replace(".0", "")
        n < 1_000_000L -> "${n / 1_000L}N"
        n < 10_000_000L -> String.format(Locale.US, "%.1fTr", n / 1_000_000.0).replace(".0", "")
        else -> "${n / 1_000_000L}Tr"
    }

    fun fetchVotes(videoId: String, onResult: (VoteCounts) -> Unit) {
        if (videoId.isBlank() || videoId.length < 6) {
            onResult(VoteCounts("", ""))
            return
        }
        synchronized(cacheLock) {
            cache[videoId]?.let {
                onResult(it)
                return
            }
        }
        executor.execute {
            // null = lỗi tạm thời (mạng/server): trả rỗng nhưng KHÔNG lưu cache để lần sau thử lại
            val votes: VoteCounts? = try {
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
                    val obj = JSONObject(raw)
                    VoteCounts(
                        likes = formatCount(obj.optLong("likes", -1L)),
                        dislikes = formatCount(obj.optLong("dislikes", -1L))
                    )
                } else {
                    conn.disconnect()
                    if (code == HttpURLConnection.HTTP_NOT_FOUND) VoteCounts("", "") else null
                }
            } catch (_: Exception) {
                null
            }
            if (votes != null) {
                synchronized(cacheLock) {
                    cache[videoId] = votes
                }
            }
            onResult(votes ?: VoteCounts("", ""))
        }
    }
}
