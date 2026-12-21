package com.akhilesh.vdownloader

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Thin wrapper around yt-dlp (bundled through youtubedl-android). */
object Engine {

    private val mutex = Mutex()
    private val updateLock = Mutex()   // downloads wait while yt-dlp is being replaced
    @Volatile private var ready = false

    /** Waits for any running engine update to finish. */
    suspend fun awaitUpdate() = updateLock.withLock { }

    /** Removes tracking junk (?igsh=, ?hvrq=…) from Instagram links. */
    fun cleanUrl(url: String): String {
        val u = url.trim()
        return if (Regex("""^https?://(www\.)?instagram\.com/""").containsMatchIn(u)) u.substringBefore('?').substringBefore('#') else u
    }

    /** Options that make yt-dlp more patient with sites that throttle anonymous requests. */
    private fun addCommon(r: YoutubeDLRequest) {
        r.addOption("--retries", "5")
        r.addOption("--extractor-retries", "3")
        r.addOption("--retry-sleep", "extractor:exp=2:20")
    }

    /**
     * Runs [block] up to 3 times when the site refused (rate limit) or the network lookup failed.
     * attempt > 0 means "retrying": callers then force IPv4, which fixes "[Errno 7]" on many networks.
     */
    suspend fun <T> withRetry(block: suspend (attempt: Int) -> T): T {
        var wait = 3000L
        for (attempt in 0 until 2) {
            try { return block(attempt) } catch (e: Exception) {
                if (!isBlocked(e) && !isNetwork(e)) throw e
                kotlinx.coroutines.delay(wait); wait *= 2
            }
        }
        return block(2)
    }

    class FriendlyException(msg: String) : Exception(msg)

    suspend fun ensureReady(ctx: Context) {
        if (ready) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!ready) {
                    YoutubeDL.getInstance().init(ctx.applicationContext)
                    FFmpeg.getInstance().init(ctx.applicationContext)
                    runCatching { installBundledYtdlp(ctx.applicationContext) }
                    version = currentVersion()
                    ready = true
                }
            }
        }
    }

    /** yt-dlp version the app is running right now (shown in the ⋮ menu). */
    @Volatile var version: String? = null
        private set

    /** Asks yt-dlp itself for its version, e.g. 2026.12.20.233810. */
    fun currentVersion(): String? = runCatching {
        val r = YoutubeDLRequest(emptyList<String>()).apply { addOption("--version") }
        YoutubeDL.getInstance().execute(r).out.trim().lines().last().trim()
    }.getOrNull()

    /**
     * Every APK carries the newest nightly yt-dlp (downloaded by the build on GitHub).
     * If it is newer than the copy on the phone, swap it in — same file the library runs.
     */
    private fun installBundledYtdlp(ctx: Context) {
        val bundled = runCatching { ctx.assets.open("yt-dlp.version").bufferedReader().use { it.readText().trim() } }
            .getOrNull()?.removePrefix("v") ?: return
        val target = File(File(File(ctx.noBackupFilesDir, "youtubedl-android"), "yt-dlp"), "yt-dlp")
        if (!target.exists()) return
        val current = currentVersion()
        if (current != null && current >= bundled) return
        val tmp = File(target.parentFile, "yt-dlp.new")
        ctx.assets.open("yt-dlp").use { input -> tmp.outputStream().use { input.copyTo(it) } }
        if (!tmp.renameTo(target)) { target.delete(); tmp.renameTo(target) }
    }

    /** Reads title, thumbnail, length and available qualities without downloading. */
    suspend fun fetchPreview(ctx: Context, url: String): MediaPreview = withContext(Dispatchers.IO) {
        // Instagram: the app's own anonymous reader first (fast, no Python networking), yt-dlp second.
        if (InstagramClient.shortcode(url) != null) {
            val native = runCatching { InstagramClient.fetch(url) }
            native.getOrNull()?.let { return@withContext previewFromInstagram(url, it) }
            return@withContext try {
                ytdlpPreview(ctx, url)
            } catch (e: Exception) {
                val detail = e.message.orEmpty().lines().lastOrNull { "ERROR" in it }?.removePrefix("ERROR: ")?.take(160)
                    ?: e.message.orEmpty().take(160)
                throw FriendlyException(
                    "Instagram didn't share this post with the app (both methods tried, yt-dlp ${version ?: "?"}). " +
                        "Common causes: the post is private or age-restricted, or Instagram is briefly limiting your network. " +
                        "Try again in a few minutes, or switch between Wi-Fi and mobile data.\n\nDetails: $detail"
                )
            }
        }
        ytdlpPreview(ctx, url)
    }

    private suspend fun ytdlpPreview(ctx: Context, url: String): MediaPreview {
        ensureReady(ctx)
        awaitUpdate()
        val out = withRetry { attempt ->
            val req = YoutubeDLRequest(url).apply {
                addCommon(this)
                if (attempt > 0) addOption("--force-ipv4")
                addOption("--dump-single-json")
                addOption("--flat-playlist")
                addOption("--no-playlist")
                addOption("--no-warnings")
            }
            YoutubeDL.getInstance().execute(req).out
        }
        val start = out.indexOf('{')
        require(start >= 0) { "Couldn't read this link" }
        return parsePreview(url, JSONObject(out.substring(start)))
    }

    /** Finds a format the phone can stream for the preview: video+audio in one file, or an HLS playlist. */
    private fun pickStream(j: JSONObject): Pair<String, Map<String, String>> {
        fun headersOf(o: JSONObject?): Map<String, String> {
            val h = o?.optJSONObject("http_headers") ?: return emptyMap()
            return h.keys().asSequence().associateWith { h.optString(it) }
        }
        val formats = j.optJSONArray("formats")
        if (formats != null) {
            var best: JSONObject? = null
            var hls: JSONObject? = null
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val proto = f.str("protocol")
                val hasBoth = f.str("vcodec") !in listOf("none", "") && f.str("acodec") !in listOf("none", "")
                val h = f.optInt("height", 0)
                if (hasBoth && proto.startsWith("http") && f.str("url").isNotBlank() && h <= 720) {
                    if (best == null || h > best.optInt("height", 0)) best = f
                }
                if (proto.startsWith("m3u8") && f.str("manifest_url").isNotBlank() && hls == null) hls = f
            }
            best?.let { return it.str("url") to headersOf(it) }
            hls?.let { return it.str("manifest_url") to headersOf(it) }
        }
        val direct = j.str("url")
        return if (direct.isNotBlank()) direct to headersOf(j) else "" to emptyMap()
    }

    private fun previewFromInstagram(url: String, p: InstagramClient.Post): MediaPreview {
        val videos = p.items.count { it.isVideo }
        val title = p.caption.lineSequence().firstOrNull { it.isNotBlank() }?.take(80)
            ?: "Instagram ${if (videos > 0) "reel" else "post"} by ${p.username.ifBlank { p.shortcode }}"
        return MediaPreview(
            url = url, title = title, uploader = p.username.let { if (it.isBlank()) "" else "@$it" },
            thumbnail = p.thumbnail, durationSec = p.items.firstOrNull { it.isVideo }?.durationSec ?: 0,
            site = "Instagram", isPlaylist = false, playlistCount = p.items.size,
            qualities = listOf(QualityOption(null, null)), audioApproxBytes = null, direct = p.items,
            streamUrl = p.items.firstOrNull { it.isVideo }?.url.orEmpty(),
            streamHeaders = mapOf("User-Agent" to InstagramClient.UA, "Referer" to "https://www.instagram.com/"),
        )
    }

    private fun JSONObject.str(key: String): String = if (isNull(key)) "" else optString(key)

    private fun JSONObject.size(): Long? {
        val a = optLong("filesize", 0L)
        val b = optLong("filesize_approx", 0L)
        return (if (a > 0) a else b).takeIf { it > 0 }
    }

    private fun bestThumb(j: JSONObject): String {
        j.str("thumbnail").takeIf { it.isNotBlank() }?.let { return it }
        val arr: JSONArray = j.optJSONArray("thumbnails") ?: return ""
        for (i in arr.length() - 1 downTo 0) {
            val u = arr.optJSONObject(i)?.str("url").orEmpty()
            if (u.isNotBlank()) return u
        }
        return ""
    }

    private fun parsePreview(url: String, j: JSONObject): MediaPreview {
        val isPlaylist = j.str("_type") == "playlist"
        val entries = j.optJSONArray("entries")

        var thumb = bestThumb(j)
        if (thumb.isBlank() && entries != null && entries.length() > 0) {
            thumb = entries.optJSONObject(0)?.let { bestThumb(it) }.orEmpty()
        }

        val heightSizes = sortedMapOf<Int, Long?>(compareByDescending { it })
        var audioBytes: Long? = null
        val formats = j.optJSONArray("formats")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val v = f.str("vcodec"); val a = f.str("acodec")
                val h = f.optInt("height", 0)
                val s = f.size()
                if (v != "none" && h > 0) {
                    val prev = heightSizes[h]
                    heightSizes[h] = listOfNotNull(prev, s).maxOrNull()
                } else if (v == "none" && a != "none" && a.isNotBlank()) {
                    if (s != null && (audioBytes == null || s > audioBytes!!)) audioBytes = s
                }
            }
        }

        val qualities = buildList {
            add(QualityOption(null, heightSizes.values.firstOrNull()?.plus(audioBytes ?: 0)))
            heightSizes.entries.take(8).forEach { (h, s) ->
                add(QualityOption(h, s?.plus(audioBytes ?: 0)))
            }
        }

        val (stream, headers) = pickStream(j)
        return MediaPreview(
            streamUrl = stream, streamHeaders = headers,
            url = url,
            title = j.str("title").ifBlank { j.str("id") }.ifBlank { "Untitled" },
            uploader = j.str("uploader").ifBlank { j.str("channel") }.ifBlank { j.str("uploader_id") },
            thumbnail = thumb,
            durationSec = j.optDouble("duration", 0.0).let { if (it.isNaN()) 0L else it.toLong() },
            site = j.str("extractor_key").ifBlank { j.str("extractor") },
            isPlaylist = isPlaylist,
            playlistCount = entries?.length() ?: 0,
            qualities = qualities,
            audioApproxBytes = audioBytes,
        )
    }

    /** [local] = convert/trim a file already on the phone (file:// URL) instead of downloading. */
    fun buildRequest(ctx: Context, o: DownloadOptions, outDir: File, attempt: Int = 0, local: Boolean = false): YoutubeDLRequest {
        val r = YoutubeDLRequest(o.url)
        if (local) r.addOption("--enable-file-urls") else addCommon(r)
        if (attempt > 0) r.addOption("--force-ipv4")
        r.addOption("-o", File(outDir, "%(title).120B [%(id)s].%(ext)s").absolutePath)
        r.addOption("--no-mtime")
        r.addOption("--no-warnings")
        r.addOption(if (o.playlist) "--yes-playlist" else "--no-playlist")

        if (o.mode == Mode.AUDIO) {
            r.addOption("-f", "ba/b")
            r.addOption("-x")
            r.addOption("--audio-format", o.audioFormat)
            r.addOption("--audio-quality", o.audioQuality)
            if (o.audioFormat == "mp3" || o.audioFormat == "m4a") r.addOption("--embed-thumbnail")
            r.addOption("--embed-metadata")
        } else {
            val h = o.height
            r.addOption("-f", if (h != null) "bv*[height<=$h]+ba/b[height<=$h]/bv*+ba/b" else "bv*+ba/b")
            if (o.preferH264) r.addOption("-S", "vcodec:h264,acodec:m4a")
            r.addOption("--merge-output-format", "mp4")
            r.addOption("--embed-metadata")
            if (o.subtitles) {
                r.addOption("--write-subs")
                r.addOption("--write-auto-subs")
                r.addOption("--sub-langs", "en.*,en")
                r.addOption("--embed-subs")
            }
        }

        if (o.trimStart.isNotBlank() || o.trimEnd.isNotBlank()) {
            val s = o.trimStart.trim().ifBlank { "0" }
            val e = o.trimEnd.trim().ifBlank { "inf" }
            r.addOption("--download-sections", "*$s-$e")
            r.addOption("--force-keyframes-at-cuts")
        }
        return r
    }

    suspend fun update(ctx: Context): String {
        ensureReady(ctx)
        return updateLock.withLock { withContext(Dispatchers.IO) {
            val status = YoutubeDL.getInstance().updateYoutubeDL(ctx.applicationContext, YoutubeDL.UpdateChannel._NIGHTLY)
            val v = currentVersion()
            version = v
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "yt-dlp updated to $v"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "yt-dlp is up to date ($v)"
                else -> "yt-dlp version: $v"
            }
        } }
    }

    /** True when the site refused an anonymous request (rate limit / "login required"). */
    fun isBlocked(e: Throwable): Boolean {
        val m = e.message.orEmpty().lowercase()
        return "login required" in m || "--cookies" in m || "rate-limit" in m || "sign in" in m
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    fun isNetwork(e: Throwable): Boolean {
        val m = e.message.orEmpty().lowercase()
        return listOf("errno 7", "no address associated", "name resolution", "errno -3", "network is unreachable",
            "timed out", "connection reset", "unable to download webpage").any { it in m }
    }

    /** yt-dlp errors are long; keep the line that explains the problem. */
    fun friendlyError(e: Throwable): String {
        if (e is FriendlyException) return e.message.orEmpty()
        if (isNetwork(e)) return "Couldn't reach the site. Check your internet; if you use a VPN, ad-blocking DNS or Data Saver for this app, turn it off and try again."
        if (isBlocked(e)) return "The site refused right now (usually a short rate limit, or the content is private). Try again in a few minutes."
        val msg = e.message.orEmpty()
        val line = msg.lines().lastOrNull { it.contains("ERROR") } ?: msg.lines().firstOrNull { it.isNotBlank() }
        return (line ?: "Something went wrong").removePrefix("ERROR: ").take(240)
    }
}
