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

            val request = Engine.buildRequest(applicationContext, o, outDir)
            var last = 0L
            withContext(Dispatchers.IO) {
                Engine.withRetry { YoutubeDL.getInstance().execute(request, id.toString()) { progress, eta, line ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - last > 700) {
                        last = now
                        setProgressAsync(workDataOf(KEY_PROGRESS to progress, KEY_ETA to eta, KEY_LINE to line.take(140)))
                        nm.notify(notifId, buildProgressNotification(o.title, progress, line))
                    }
                } }
            }

            setProgressAsync(workDataOf(KEY_PROGRESS to 100f, KEY_LINE to "Saving…"))
            val files = outDir.walkTopDown()
                .filter { it.isFile && it.extension.lowercase() in MediaSaver.MEDIA_EXT }
                .toList()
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
            notifyFinished(o.title, if (saved.size > 1) "${saved.size} files saved" else "Saved to ${folderOf(saved[0].mime)}")
            Result.success(workDataOf(KEY_URI to saved[0].uri.toString(), KEY_MIME to saved[0].mime, KEY_COUNT to saved.size))
        } catch (e: Exception) {
            if (isStopped) Result.failure(workDataOf(KEY_ERROR to "Cancelled"))
            else fail(o, if (Engine.isBlocked(e)) BLOCKED_MSG else Engine.friendlyError(e))
        } finally {
            outDir.deleteRecursively()
        }
    }

    private fun folderOf(mime: String) = if (mime.startsWith("audio")) "Music/VDownloader" else "Movies/VDownloader"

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

    private fun notifyFinished(title: String, text: String) {
        nm.notify(
            notifId + 1,
            NotificationCompat.Builder(applicationContext, App.CHANNEL_DONE)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(title.ifBlank { "Download" })
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent())
                .build()
        )
    }

    companion object {
        const val BLOCKED_MSG = "The site refused right now (usually a short rate limit). Try again in a few minutes."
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
