package com.akhilesh.vdownloader

import androidx.work.Data
import androidx.work.workDataOf

/** One choice in the video quality picker. height == null means "Best available". */
data class QualityOption(val height: Int?, val approxBytes: Long?) {
    val label: String get() = if (height == null) "Best" else "${height}p"
}

/** What the preview card shows after a link is checked. */
data class MediaPreview(
    val url: String,
    val title: String,
    val uploader: String,
    val thumbnail: String,
    val durationSec: Long,
    val site: String,
    val isPlaylist: Boolean,
    val playlistCount: Int,
    val qualities: List<QualityOption>,
    val audioApproxBytes: Long?,
    /** Filled when the app read the post itself (Instagram): direct file links. */
    val direct: List<InstagramClient.Item> = emptyList(),
    /** A link the built-in player can stream for the preview (may be blank). */
    val streamUrl: String = "",
    val streamHeaders: Map<String, String> = emptyMap(),
)

/** Something to play in the built-in player: a preview stream or a downloaded file. */
data class PlayItem(
    val uri: String,
    val title: String,
    val thumbnail: String = "",
    val isAudio: Boolean = false,
    val headers: Map<String, String> = emptyMap(),
    val mime: String? = null,
)

enum class Mode { VIDEO, AUDIO }

data class DownloadOptions(
    val url: String = "",
    val title: String = "",
    val thumbnail: String = "",
    val mode: Mode = Mode.VIDEO,
    val height: Int? = null,
    val audioFormat: String = "mp3",      // mp3 | m4a | opus
    val audioQuality: String = "0",       // 0 = best, or 192K / 128K
    val subtitles: Boolean = false,
    val preferH264: Boolean = true,
    val playlist: Boolean = false,
    val trimStart: String = "",
    val trimEnd: String = "",
    val directUrls: List<String> = emptyList(),
    val directIsVideo: List<Boolean> = emptyList(),
) {
    fun toData(): Data = workDataOf(
        "url" to url, "title" to title, "thumbnail" to thumbnail,
        "mode" to mode.name, "height" to (height ?: -1),
        "audioFormat" to audioFormat, "audioQuality" to audioQuality,
        "subtitles" to subtitles, "preferH264" to preferH264, "playlist" to playlist,
        "trimStart" to trimStart, "trimEnd" to trimEnd,
        "directUrls" to directUrls.toTypedArray(), "directIsVideo" to directIsVideo.toBooleanArray(),
    )

    companion object {
        fun fromData(d: Data) = DownloadOptions(
            url = d.getString("url").orEmpty(),
            title = d.getString("title").orEmpty(),
            thumbnail = d.getString("thumbnail").orEmpty(),
            mode = Mode.valueOf(d.getString("mode") ?: Mode.VIDEO.name),
            height = d.getInt("height", -1).takeIf { it > 0 },
            audioFormat = d.getString("audioFormat") ?: "mp3",
            audioQuality = d.getString("audioQuality") ?: "0",
            subtitles = d.getBoolean("subtitles", false),
            preferH264 = d.getBoolean("preferH264", true),
            playlist = d.getBoolean("playlist", false),
            trimStart = d.getString("trimStart").orEmpty(),
            trimEnd = d.getString("trimEnd").orEmpty(),
            directUrls = d.getStringArray("directUrls")?.toList().orEmpty(),
            directIsVideo = d.getBooleanArray("directIsVideo")?.toList().orEmpty(),
        )
    }
}

fun formatBytes(bytes: Long?): String {
    if (bytes == null || bytes <= 0) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) "%.1f GB".format(mb / 1024) else if (mb >= 1) "%.0f MB".format(mb) else "%.0f KB".format(bytes / 1024.0)
}

fun formatDuration(sec: Long): String {
    if (sec <= 0) return ""
    val h = sec / 3600; val m = (sec % 3600) / 60; val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** Accepts 90, 1:30 or 1:02:30. */
fun isValidTime(t: String) = t.isBlank() || Regex("""^\d+(:\d{1,2}){0,2}(\.\d+)?$""").matches(t.trim())
