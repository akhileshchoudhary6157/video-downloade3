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

    /** Runs [block]; if the site refused (rate limit), waits and tries again, up to 3 times. */
    suspend fun <T> withRetry(block: suspend () -> T): T {
        var wait = 4000L
        repeat(2) {
            try { return block() } catch (e: Exception) {
                if (!isBlocked(e)) throw e
                kotlinx.coroutines.delay(wait); wait *= 2
            }
        }
        return block()
    }

    suspend fun ensureReady(ctx: Context) {
        if (ready) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                if (!ready) {
                    YoutubeDL.getInstance().init(ctx.applicationContext)
                    FFmpeg.getInstance().init(ctx.applicationContext)
                    ready = true
                }
            }
        }
    }

    /** Reads title, thumbnail, length and available qualities without downloading. */
    suspend fun fetchPreview(ctx: Context, url: String): MediaPreview {
        ensureReady(ctx)
        awaitUpdate()
        return withContext(Dispatchers.IO) {
            val req = YoutubeDLRequest(url).apply {
                addCommon(this)
                addOption("--dump-single-json")
                addOption("--flat-playlist")
                addOption("--no-playlist")
                addOption("--no-warnings")
            }
            val out = withRetry { YoutubeDL.getInstance().execute(req).out }
            val start = out.indexOf('{')
            require(start >= 0) { "Couldn't read this link" }
            parsePreview(url, JSONObject(out.substring(start)))
        }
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

        return MediaPreview(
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

    fun buildRequest(ctx: Context, o: DownloadOptions, outDir: File): YoutubeDLRequest {
        val r = YoutubeDLRequest(o.url)
        addCommon(r)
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
            val status = YoutubeDL.getInstance().updateYoutubeDL(ctx.applicationContext, YoutubeDL.UpdateChannel._STABLE)
            val v = YoutubeDL.getInstance().version(ctx.applicationContext)
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Engine updated to $v"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Engine is up to date ($v)"
                else -> "Engine version: $v"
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

    /** yt-dlp errors are long; keep the line that explains the problem. */
    fun friendlyError(e: Throwable): String {
        val msg = e.message.orEmpty()
        val line = msg.lines().lastOrNull { it.contains("ERROR") } ?: msg.lines().firstOrNull { it.isNotBlank() }
        return (line ?: "Something went wrong").removePrefix("ERROR: ").take(240)
    }
}
