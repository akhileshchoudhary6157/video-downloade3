package com.akhilesh.vdownloader

import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Anonymous Instagram reader that runs in Android's own network stack (not yt-dlp's Python),
 * so it also works where yt-dlp hits DNS errors. It asks Instagram the same way its own
 * website does for logged-out visitors, and falls back to the public embed page.
 */
object InstagramClient {

    data class Item(val url: String, val isVideo: Boolean, val durationSec: Long)
    data class Post(val shortcode: String, val username: String, val caption: String, val thumbnail: String, val items: List<Item>)

    const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val APP_ID = "936619743392459"
    private const val LSD = "AVqbxe3J_YA"
    // Instagram rotates these query ids now and then; several are tried in order.
    private val DOC_IDS = listOf("8845758582119845", "24368985919464652", "9496392173716084")

    private val SHORTCODE = Regex("""instagram\.com/(?:[A-Za-z0-9_.]+/)?(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)""")

    fun shortcode(url: String): String? = SHORTCODE.find(url)?.groupValues?.get(1)

    /** Tries every anonymous method; throws if Instagram refuses all of them. */
    fun fetch(url: String): Post {
        val code = shortcode(url) ?: throw IOException("Not an Instagram post or reel link")
        val errors = mutableListOf<String>()
        for (doc in DOC_IDS) {
            try { graphql(code, doc)?.let { return it } } catch (e: Exception) { errors += e.message.orEmpty() }
        }
        try { embed(code)?.let { return it } } catch (e: Exception) { errors += e.message.orEmpty() }
        throw IOException("Instagram returned no media (${errors.filter { it.isNotBlank() }.distinct().joinToString("; ").take(160)})")
    }

    private fun graphql(code: String, docId: String): Post? {
        val vars = JSONObject()
            .put("shortcode", code)
            .put("fetch_tagged_user_count", JSONObject.NULL)
            .put("hoisted_comment_id", JSONObject.NULL)
            .put("hoisted_reply_id", JSONObject.NULL)
        val form = listOf(
            "av" to "0", "__d" to "www", "__user" to "0", "__a" to "1", "__req" to "3",
            "lsd" to LSD, "jazoest" to "2957",
            "fb_api_caller_class" to "RelayModern",
            "fb_api_req_friendly_name" to "PolarisPostActionLoadPostQueryQuery",
            "variables" to vars.toString(), "server_timestamps" to "true", "doc_id" to docId,
        ).joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }

        val c = open("https://www.instagram.com/graphql/query", code)
        c.requestMethod = "POST"
        c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.setRequestProperty("X-IG-App-ID", APP_ID)
        c.setRequestProperty("X-FB-LSD", LSD)
        c.setRequestProperty("X-ASBD-ID", "129477")
        c.setRequestProperty("Sec-Fetch-Site", "same-origin")
        c.setRequestProperty("Origin", "https://www.instagram.com")
        c.outputStream.use { it.write(form.toByteArray()) }
        val body = read(c)
        val media = runCatching { JSONObject(body).optJSONObject("data")?.optJSONObject("xdt_shortcode_media") }.getOrNull()
            ?: return null
        return parseMedia(code, media)
    }

    private fun parseMedia(code: String, m: JSONObject): Post? {
        fun JSONObject.s(k: String) = if (isNull(k)) "" else optString(k)
        val caption = m.optJSONObject("edge_media_to_caption")?.optJSONArray("edges")
            ?.optJSONObject(0)?.optJSONObject("node")?.s("text").orEmpty()
        val nodes = mutableListOf<JSONObject>()
        val side = m.optJSONObject("edge_sidecar_to_children")?.optJSONArray("edges")
        if (side != null && side.length() > 0) {
            for (i in 0 until side.length()) side.optJSONObject(i)?.optJSONObject("node")?.let(nodes::add)
        } else nodes += m
        val items = nodes.mapNotNull { n ->
            val video = n.optBoolean("is_video")
            val u = if (video) n.s("video_url") else n.s("display_url")
            if (u.isBlank()) null else Item(u, video, n.optDouble("video_duration", 0.0).let { if (it.isNaN()) 0L else it.toLong() })
        }
        if (items.isEmpty()) return null
        return Post(code, m.optJSONObject("owner")?.s("username").orEmpty(), caption, m.s("display_url"), items)
    }

    private fun embed(code: String): Post? {
        var html = read(open("https://www.instagram.com/p/$code/embed/captioned/", code))
        repeat(3) {
            html = html.replace("\\/", "/").replace("\\\"", "\"").replace("\\u0026", "&").replace("\\\\", "\\")
        }
        html = html.replace("&amp;", "&")
        val videos = Regex(""""video_url":"(https:[^"]+)"""").findAll(html).map { it.groupValues[1] }.distinct().toList()
        val thumb = Regex(""""display_url":"(https:[^"]+)"""").find(html)?.groupValues?.get(1)
            ?: Regex("""class="EmbeddedMediaImage"[^>]*src="(https:[^"]+)"""").find(html)?.groupValues?.get(1)
            ?: ""
        val user = Regex(""""username":"([A-Za-z0-9_.]+)"""").find(html)?.groupValues?.get(1).orEmpty()
        val items = if (videos.isNotEmpty()) videos.map { Item(it, true, 0) }
        else if (thumb.isNotBlank()) listOf(Item(thumb, false, 0)) else return null
        return Post(code, user, "", thumb, items)
    }

    private fun open(url: String, code: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            setRequestProperty("Referer", "https://www.instagram.com/p/$code/")
        }

    private fun read(c: HttpURLConnection): String {
        val code = c.responseCode
        if (code !in 200..299) throw IOException("HTTP $code")
        return c.inputStream.bufferedReader().use { it.readText() }
    }

    /** Downloads a CDN file with progress (0–100), retrying network hiccups. */
    fun download(url: String, dest: File, onProgress: (Float) -> Unit) {
        var lastError: Exception? = null
        repeat(3) { attempt ->
            try {
                val c = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000; readTimeout = 30000
                    setRequestProperty("User-Agent", UA)
                    setRequestProperty("Referer", "https://www.instagram.com/")
                }
                if (c.responseCode !in 200..299) throw IOException("HTTP ${c.responseCode}")
                val total = c.contentLengthLong
                var done = 0L
                c.inputStream.use { input ->
                    dest.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); done += n
                            if (total > 0) onProgress(done * 100f / total)
                        }
                    }
                }
                return
            } catch (e: Exception) {
                lastError = e
                Thread.sleep(1500L * (attempt + 1))
            }
        }
        throw lastError ?: IOException("Download failed")
    }
}
