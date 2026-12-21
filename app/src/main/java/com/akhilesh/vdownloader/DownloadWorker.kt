package com.akhilesh.vdownloader

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Runs one download in the background with a progress notification. */
class DownloadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val notifId = id.hashCode()

    override suspend fun doWork(): Result {
        val o = DownloadOptions.fromData(inputData)
        runCatching { setForeground(foregroundInfo(o.title, -1f, "Starting…")) }

        val outDir = File(applicationContext.cacheDir, "dl/$id")
        return try {
            Engine.ensureReady(applicationContext)
            Engine.awaitUpdate()
            outDir.deleteRecursively(); outDir.mkdirs()

            val files = if (o.directUrls.isNotEmpty()) downloadDirect(o, outDir) else downloadWithYtdlp(o, outDir)
            setProgressAsync(workDataOf(KEY_PROGRESS to 100f, KEY_LINE to "Saving…"))
            if (files.isEmpty()) return fail(o, "Download finished but no media file was produced")

            val saved = files.map { MediaSaver.save(applicationContext, it) }
            saved.forEach { s ->
                HistoryStore.add(
                    HistoryItem(
                        id = "${id}_${s.name.hashCode()}", title = if (saved.size == 1) o.title else s.name,
                        thumbnail = o.thumbnail, sourceUrl = o.url, fileUri = s.uri.toString(),
                        mime = s.mime, fileName = s.name, size = s.size, time = System.currentTimeMillis(),
                    )
                )
            }
            notifyFinished(o.title, if (saved.size > 1) "${saved.size} files saved · tap to play" else "Tap to play · ${folderOf(saved[0].mime)}",
                saved[0].uri.toString(), saved[0].mime, o.thumbnail)
            Result.success(workDataOf(KEY_URI to saved[0].uri.toString(), KEY_MIME to saved[0].mime, KEY_COUNT to saved.size))
        } catch (e: Exception) {
            if (isStopped) Result.failure(workDataOf(KEY_ERROR to "Cancelled"))
            else fail(o, Engine.friendlyError(e))
        } finally {
            outDir.deleteRecursively()
        }
    }

    private var lastReport = 0L

    private fun report(title: String, progress: Float, eta: Long, line: String) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastReport < 700) return
        lastReport = now
        setProgressAsync(workDataOf(KEY_PROGRESS to progress, KEY_ETA to eta, KEY_LINE to line.take(140)))
        nm.notify(notifId, buildProgressNotification(title, progress, line))
    }

    private fun mediaFiles(dir: File, withImages: Boolean = false) = dir.walkTopDown()
        .filter { f ->
            val e = f.extension.lowercase()
            f.isFile && (e in MediaSaver.MEDIA_EXT || (withImages && e in MediaSaver.IMAGE_EXT))
        }.toList()

    /** Normal path: yt-dlp downloads (retries with IPv4 if the network lookup fails). */
    private suspend fun downloadWithYtdlp(o: DownloadOptions, outDir: File): List<File> = withContext(Dispatchers.IO) {
        Engine.withRetry { attempt ->
            val request = Engine.buildRequest(applicationContext, o, outDir, attempt)
            YoutubeDL.getInstance().execute(request, id.toString()) { progress, eta, line ->
                report(o.title, progress, eta, line)
            }
        }
        mediaFiles(outDir)
    }

    /**
     * Instagram path: files come straight from Instagram's servers through Android's own network;
     * yt-dlp/ffmpeg then only runs on the phone when you asked for audio or a trimmed clip.
     */
    private suspend fun downloadDirect(o: DownloadOptions, outDir: File): List<File> = withContext(Dispatchers.IO) {
        val raw = File(outDir, "raw").apply { mkdirs() }
        val n = o.directUrls.size
        val base = o.title.replace(Regex("[\\\\/:*?\"<>|\\n\\r#]+"), " ").trim().take(80).ifBlank { "instagram" }
        val got = o.directUrls.mapIndexed { i, u ->
            val video = o.directIsVideo.getOrElse(i) { true }
            val f = File(raw, base + (if (n > 1) "_${i + 1}" else "") + if (video) ".mp4" else ".jpg")
            InstagramClient.download(u, f) { pct ->
                report(o.title, (i + pct / 100f) / n * 100f, -1, "Downloading ${i + 1} of $n")
            }
            f to video
        }

        val trim = o.trimStart.isNotBlank() || o.trimEnd.isNotBlank()
        if (o.mode == Mode.VIDEO && !trim) return@withContext got.map { it.first }

        val processed = File(outDir, "out").apply { mkdirs() }
        val result = mutableListOf<File>()
        for ((f, video) in got) {
            if (!video) { if (o.mode == Mode.VIDEO) result += f; continue }
            report(o.title, 100f, -1, if (o.mode == Mode.AUDIO) "Converting to ${o.audioFormat.uppercase()}…" else "Trimming…")
            val local = o.copy(url = android.net.Uri.fromFile(f).toString(), playlist = false, subtitles = false)
            YoutubeDL.getInstance().execute(Engine.buildRequest(applicationContext, local, processed, local = true), id.toString())
        }
        result + mediaFiles(processed)
    }

    private fun folderOf(mime: String) = when {
        mime.startsWith("audio") -> "Music/VDownloader"
        mime.startsWith("image") -> "Pictures/VDownloader"
        else -> "Movies/VDownloader"
    }

    private fun fail(o: DownloadOptions, msg: String): Result {
        notifyFinished(o.title, "Failed: $msg")
        return Result.failure(workDataOf(KEY_ERROR to msg))
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        applicationContext, 0,
        Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun buildProgressNotification(title: String, progress: Float, line: String) =
        NotificationCompat.Builder(applicationContext, App.CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title.ifBlank { "Downloading" })
            .setContentText(if (progress >= 0) "${progress.toInt()}%" else line)
            .setProgress(100, progress.coerceAtLeast(0f).toInt(), progress < 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent())
            .build()

    private fun foregroundInfo(title: String, progress: Float, line: String) =
        ForegroundInfo(notifId, buildProgressNotification(title, progress, line), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

    private fun notifyFinished(title: String, text: String, uri: String? = null, mime: String? = null, thumb: String = "") {
        val b = NotificationCompat.Builder(applicationContext, App.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title.ifBlank { "Download" })
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
        if (uri != null) {
            // Tapping the notification opens the app straight into the player.
            val play = Intent(applicationContext, MainActivity::class.java)
                .setAction(MainActivity.ACTION_PLAY)
                .putExtra(MainActivity.EXTRA_URI, uri).putExtra(MainActivity.EXTRA_MIME, mime)
                .putExtra(MainActivity.EXTRA_TITLE, title).putExtra(MainActivity.EXTRA_THUMB, thumb)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            b.setContentIntent(PendingIntent.getActivity(applicationContext, notifId, play,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            val share = Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType(mime ?: "*/*")
                    .putExtra(Intent.EXTRA_STREAM, android.net.Uri.parse(uri))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Share",
            )
            b.addAction(0, "Share", PendingIntent.getActivity(applicationContext, notifId + 2, share,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        }
        nm.notify(notifId + 1, b.build())
    }

    companion object {
        const val TAG = "vdl"
        const val KEY_PROGRESS = "progress"
        const val KEY_ETA = "eta"
        const val KEY_LINE = "line"
        const val KEY_URI = "uri"
        const val KEY_MIME = "mime"
        const val KEY_COUNT = "count"
        const val KEY_ERROR = "error"
    }
}
