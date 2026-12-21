package com.akhilesh.vdownloader

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Copies a finished file into the phone's Movies/ or Music/ folder so gallery and music apps see it. */
object MediaSaver {

    val MEDIA_EXT = setOf("mp4", "m4a", "mp3", "opus", "ogg", "webm", "mkv", "mov", "wav", "flac", "aac")
    val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp")

    private val MIME = mapOf(
        "mp4" to "video/mp4", "webm" to "video/webm", "mkv" to "video/x-matroska", "mov" to "video/quicktime",
        "m4a" to "audio/mp4", "mp3" to "audio/mpeg", "opus" to "audio/ogg", "ogg" to "audio/ogg",
        "wav" to "audio/wav", "flac" to "audio/flac", "aac" to "audio/aac",
        "jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "webp" to "image/webp",
    )

    data class Saved(val uri: Uri, val mime: String, val name: String, val size: Long)

    fun save(ctx: Context, file: File): Saved {
        val ext = file.extension.lowercase()
        val mime = MIME[ext] ?: "application/octet-stream"
        val vol = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val (collection, base) = when {
            mime.startsWith("audio") -> MediaStore.Audio.Media.getContentUri(vol) to Environment.DIRECTORY_MUSIC
            mime.startsWith("image") -> MediaStore.Images.Media.getContentUri(vol) to Environment.DIRECTORY_PICTURES
            else -> MediaStore.Video.Media.getContentUri(vol) to Environment.DIRECTORY_MOVIES
        }
        val folder = "$base/VDownloader"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, folder)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(collection, values) ?: error("Couldn't create file in $folder")
        try {
            resolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return Saved(uri, mime, file.name, file.length())
    }
}
