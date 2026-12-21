package com.mochitube.player

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

object SponsorBlockClient {

    private val executor = Executors.newSingleThreadExecutor()
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, String>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 40
    }

    fun fetchSegmentsJson(videoId: String, onResult: (String) -> Unit) {
        if (videoId.isBlank() || videoId.length < 6) {
            onResult("[]")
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
            val result: String? = try {
                val cats = URLEncoder.encode("[\"sponsor\",\"selfpromo\",\"interaction\"]", "UTF-8")
                val vid = URLEncoder.encode(videoId, "UTF-8")
                val endpoint = "https://sponsor.ajay.app/api/skipSegments?videoID=$vid&categories=$cats"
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
                    val arr = JSONArray(raw)
                    val compact = JSONArray()
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val seg = item.optJSONArray("segment") ?: continue
                        if (seg.length() < 2) continue
                        val start = seg.optDouble(0, -1.0)
                        val end = seg.optDouble(1, -1.0)
                        val cat = item.optString("category", "sponsor")
                        if (start >= 0.0 && end > start + 1.0) {
                            compact.put(JSONArray().apply {
                                put(start)
                                put(end)
                                put(cat)
                            })
                        }
                    }
                    compact.toString()
                } else {
                    conn.disconnect()
                    // 404 nghĩa là video không có đoạn nào được đánh dấu
                    if (code == HttpURLConnection.HTTP_NOT_FOUND) "[]" else null
                }
            } catch (_: Exception) {
                null
            }
            if (result != null) {
                synchronized(cacheLock) {
                    cache[videoId] = result
                }
            }
            onResult(result ?: "[]")
        }
    }
}
