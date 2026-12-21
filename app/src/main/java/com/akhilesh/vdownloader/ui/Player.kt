package com.akhilesh.vdownloader.ui

import android.net.Uri
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.akhilesh.vdownloader.InstagramClient
import com.akhilesh.vdownloader.PlayItem

/** A video/audio player that streams web links (with the right headers) or plays saved files. */
@OptIn(UnstableApi::class)
@Composable
fun MediaPlayer(item: PlayItem, modifier: Modifier = Modifier, autoPlay: Boolean = true, onError: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val player = remember(item.uri) {
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent(item.headers["User-Agent"] ?: InstagramClient.UA)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(item.headers.filterKeys { !it.equals("User-Agent", true) })
        val factory = DefaultMediaSourceFactory(DefaultDataSource.Factory(ctx, http))
        ExoPlayer.Builder(ctx).setMediaSourceFactory(factory).build().apply {
            val b = MediaItem.Builder().setUri(Uri.parse(item.uri))
                .setMediaMetadata(MediaMetadata.Builder().setTitle(item.title).build())
            if (".m3u8" in item.uri || "manifest" in item.uri) b.setMimeType(MimeTypes.APPLICATION_M3U8)
            setMediaItem(b.build())
            prepare()
            playWhenReady = autoPlay
        }
    }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) = onError(error.errorCodeName)
        }
        player.addListener(l)
        onDispose { player.removeListener(l); player.release() }
    }
    AndroidView(
        modifier = modifier.background(Color.Black),
        factory = { c ->
            PlayerView(c).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                this.player = player
                useController = true
                setShowNextButton(false); setShowPreviousButton(false)
            }
        },
    )
}

/** Full-screen player for downloaded files (and for files opened from the notification). */
@Composable
fun PlayerDialog(item: PlayItem, onClose: () -> Unit, onShare: () -> Unit, onOpenWith: () -> Unit) {
    var error by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (item.isAudio) {
                // Big artwork with the player controls under it.
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.weight(1f))
                    Thumbnail(item.thumbnail, Modifier.fillMaxWidth(0.8f), corner = 24)
                    Spacer(Modifier.weight(1f))
                    MediaPlayer(item, Modifier.fillMaxWidth().padding(bottom = 32.dp).fillMaxHeight(0.25f)) { error = it }
                }
            } else {
                MediaPlayer(item, Modifier.fillMaxSize()) { error = it }
            }
            Row(
                Modifier.fillMaxWidth().statusBarsPadding()
                    .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color(0xAA000000), Color.Transparent)))
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close", tint = Color.White) }
                Text(item.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                androidx.compose.material3.TextButton(onClick = onOpenWith) { Text("Open with", color = Color.White) }
                IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share", tint = Color.White) }
            }
            error?.let {
                Text("Can't play here ($it). Try \"Open with\".", color = Color.White,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)
                        .background(Color(0xCCB00020), MaterialTheme.shapes.medium).padding(12.dp))
            }
        }
    }
}
