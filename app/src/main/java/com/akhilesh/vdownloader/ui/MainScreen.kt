package com.akhilesh.vdownloader.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import coil.compose.AsyncImage
import com.akhilesh.vdownloader.DownloadOptions
import com.akhilesh.vdownloader.HistoryItem
import com.akhilesh.vdownloader.JobUi
import com.akhilesh.vdownloader.MainViewModel
import com.akhilesh.vdownloader.MediaPreview
import com.akhilesh.vdownloader.Mode
import com.akhilesh.vdownloader.PlayItem
import com.akhilesh.vdownloader.formatBytes
import com.akhilesh.vdownloader.formatDuration
import com.akhilesh.vdownloader.isValidTime
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val ui by vm.state.collectAsState()
    val jobs by vm.jobs.collectAsState()
    val history by vm.history.collectAsState()
    val playing by vm.playing.collectAsState()
    val finished by vm.justFinished.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val ctx = LocalContext.current

    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = Brand.Surface) {
                val colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White, selectedTextColor = Brand.Pink, indicatorColor = Brand.Pink,
                    unselectedIconColor = Color(0xFF9A92C2), unselectedTextColor = Color(0xFF9A92C2),
                )
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 }, colors = colors,
                    icon = { Icon(Icons.Default.Home, null) }, label = { Text("Download") })
                val active = jobs.count { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 }, colors = colors,
                    icon = { Icon(Icons.Default.List, null) },
                    label = { Text(if (active > 0) "Library · $active ⏳" else "Library (${history.size})") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(bottom = pad.calculateBottomPadding()).fillMaxSize()) {
            Header(ui.engineVersion, ui.updating, vm)
            Box(Modifier.weight(1f)) {
                if (tab == 0) DownloadTab(vm, ui.url, ui.loading, ui.error, ui.blocked, ui.preview, ui.options, jobs)
                else LibraryTab(history, vm)
            }
        }
    }

    playing?.let { item ->
        PlayerDialog(
            item = item, onClose = vm::closePlayer,
            onShare = { shareFile(ctx, item.uri, item.mime ?: "*/*") },
            onOpenWith = { openExternal(ctx, item.uri, item.mime) },
        )
    }

    finished?.let { job ->
        val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = vm::dismissFinished, sheetState = sheet, containerColor = Brand.Surface) {
            ReadySheet(job,
                onPlay = { vm.dismissFinished(); vm.play(job.toPlayItem()) },
                onShare = { shareFile(ctx, job.fileUri!!, job.mime ?: "*/*") },
                onOpenWith = { openExternal(ctx, job.fileUri!!, job.mime) },
            )
        }
    }
}

private fun JobUi.toPlayItem() = PlayItem(fileUri!!, title, thumbnail, mime?.startsWith("audio") == true, mime = mime)
private fun HistoryItem.toPlayItem() = PlayItem(fileUri, title, thumbnail, mime.startsWith("audio"), mime = mime)

/* ---------------------------------------------------------------- header */

@Composable
private fun Header(version: String?, updating: Boolean, vm: MainViewModel) {
    var menu by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(Brand.gradient)
            .statusBarsPadding()
            .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 18.dp),
    ) {
        Column {
            Text("VDownloader", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
            Text("Paste · Preview · Save", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
        }
        Box(Modifier.align(Alignment.TopEnd)) {
            IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu", tint = Color.White) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("yt-dlp " + (version ?: "loading…")) }, enabled = false, onClick = {})
                DropdownMenuItem(
                    text = { Text(if (updating) "Updating engine…" else "Update download engine") },
                    leadingIcon = { Icon(Icons.Default.Refresh, null) },
                    enabled = !updating, onClick = { menu = false; vm.updateEngine() },
                )
                DropdownMenuItem(text = { Text("Clear finished downloads") }, onClick = { menu = false; vm.clearFinished() })
                DropdownMenuItem(text = { Text("Clear library list") }, onClick = { menu = false; vm.clearHistory() })
            }
        }
    }
}

/* ---------------------------------------------------------------- download tab */

@Composable
private fun DownloadTab(
    vm: MainViewModel, url: String, loading: Boolean, error: String?, blocked: Boolean,
    preview: MediaPreview?, options: DownloadOptions, jobs: List<JobUi>,
) {
    val ctx = LocalContext.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            GlowCard {
                OutlinedTextField(
                    value = url, onValueChange = vm::setUrl,
                    placeholder = { Text("Paste a YouTube or Instagram link") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Brand.Pink, unfocusedBorderColor = Brand.SurfaceHigh,
                        focusedContainerColor = Brand.Bg, unfocusedContainerColor = Brand.Bg,
                    ),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { vm.preview() }),
                    trailingIcon = { if (url.isNotEmpty()) IconButton(onClick = { vm.setUrl("") }) { Icon(Icons.Default.Clear, "Clear") } },
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientButton("📋  Paste", Modifier.weight(1f), brush = Brush.horizontalGradient(listOf(Brand.Violet, Brand.Cyan))) {
                        val clip = ctx.getSystemService(ClipboardManager::class.java)
                        val text = clip.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                        if (text.isNotBlank()) vm.onSharedText(text) else Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                    }
                    GradientButton("🔍  Preview", Modifier.weight(1f), enabled = !loading && url.isNotBlank()) { vm.preview() }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("YouTube", "Instagram", "X", "Facebook", "TikTok", "1000+ more").forEach { SitePill(it) }
                }
            }
        }

        if (loading) item { LoadingCard() }

        if (error != null) item {
            Column(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.errorContainer).padding(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text("Couldn't load this link", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onErrorContainer)
                }
                Spacer(Modifier.height(6.dp))
                Text(error, color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodyMedium)
                if (blocked) {
                    Spacer(Modifier.height(10.dp))
                    GradientButton("↻  Try again", Modifier.width(160.dp)) { vm.preview() }
                }
            }
        }

        if (preview != null) {
            item(key = "preview-" + preview.url) {
                AnimatedVisibility(visible = true, enter = fadeIn() + slideInVertically { it / 3 }) {
                    PreviewCard(preview)
                }
            }
            item(key = "options-" + preview.url) { OptionsCard(preview, options, vm) }
        }

        if (jobs.isNotEmpty()) {
            item { SectionTitle("⬇️  Downloads") }
            items(jobs, key = { it.id }) { job ->
                JobCard(job, onCancel = { vm.cancel(job.id) }, onPlay = { vm.play(job.toPlayItem()) },
                    onShare = { shareFile(ctx, job.fileUri!!, job.mime ?: "*/*") })
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Composable
private fun PreviewCard(p: MediaPreview) {
    var playInline by remember(p.url) { mutableStateOf(false) }
    var playError by remember(p.url) { mutableStateOf<String?>(null) }
    GlowCard(padding = 0.dp) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(Color.Black)) {
            if (playInline && p.streamUrl.isNotBlank()) {
                MediaPlayer(PlayItem(p.streamUrl, p.title, p.thumbnail, headers = p.streamHeaders), Modifier.fillMaxSize()) {
                    playError = it; playInline = false
                }
            } else {
                if (p.thumbnail.isNotBlank()) {
                    AsyncImage(p.thumbnail, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))))
                if (p.streamUrl.isNotBlank()) PlayBubble(Modifier.align(Alignment.Center)) { playError = null; playInline = true }
                Badge(p.site.ifBlank { "Web" }, Brand.siteColor(p.site), Modifier.align(Alignment.TopStart).padding(10.dp))
                val dur = when {
                    p.direct.size > 1 -> "${p.direct.size} items"
                    p.isPlaylist -> "Playlist · ${p.playlistCount}"
                    else -> formatDuration(p.durationSec)
                }
                if (dur.isNotBlank()) Badge(dur, Brush.linearGradient(listOf(Color(0xCC000000), Color(0xCC000000))),
                    Modifier.align(Alignment.BottomEnd).padding(10.dp))
            }
        }
        Column(Modifier.padding(16.dp)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (p.uploader.isNotBlank()) Text(p.uploader, color = Brand.Pink, style = MaterialTheme.typography.bodyMedium)
            if (p.streamUrl.isBlank()) Text("Preview playback isn't available for this link, but you can still download it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            playError?.let {
                Text("Couldn't play the preview ($it). Downloading still works.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionsCard(p: MediaPreview, o: DownloadOptions, vm: MainViewModel) {
    var showTrim by remember { mutableStateOf(false) }
    GlowCard {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ModeTile("🎬", "Video", o.mode == Mode.VIDEO, Brush.linearGradient(listOf(Brand.Violet, Brand.Pink)), Modifier.weight(1f)) {
                vm.updateOptions { it.copy(mode = Mode.VIDEO) }
            }
            ModeTile("🎵", "Audio", o.mode == Mode.AUDIO, Brush.linearGradient(listOf(Brand.Amber, Brand.Pink)), Modifier.weight(1f)) {
                vm.updateOptions { it.copy(mode = Mode.AUDIO) }
            }
        }
        Column(Modifier.animateContentSize().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (o.mode == Mode.VIDEO) {
                if (p.direct.isEmpty()) {
                    Label("Quality")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.qualities.forEach { q ->
                            val size = formatBytes(q.approxBytes)
                            ColorChip(if (size.isBlank()) q.label else "${q.label} · $size", o.height == q.height, Brand.Violet) {
                                vm.updateOptions { it.copy(height = q.height) }
                            }
                        }
                    }
                    ToggleRow("Plays on every phone (H.264)", o.preferH264) { v -> vm.updateOptions { it.copy(preferH264 = v) } }
                    ToggleRow("Add English subtitles", o.subtitles) { v -> vm.updateOptions { it.copy(subtitles = v) } }
                } else {
                    Text("✨ Original quality from Instagram", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Label("Format")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("mp3", "m4a", "opus").forEach { f ->
                        ColorChip(f.uppercase(), o.audioFormat == f, Brand.Amber) { vm.updateOptions { it.copy(audioFormat = f) } }
                    }
                }
                Label("Bitrate")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("0" to "Best", "192K" to "192 kbps", "128K" to "128 kbps").forEach { (v, l) ->
                        ColorChip(l, o.audioQuality == v, Brand.Amber) { vm.updateOptions { it.copy(audioQuality = v) } }
                    }
                }
            }
            if (p.isPlaylist) ToggleRow("Whole playlist (${p.playlistCount})", o.playlist) { v -> vm.updateOptions { it.copy(playlist = v) } }

            TextButton(onClick = { showTrim = !showTrim }) {
                Text(if (showTrim) "✂️  Hide trim" else "✂️  Trim a clip", color = Brand.Cyan)
            }
            AnimatedVisibility(showTrim) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(o.trimStart, { v -> vm.updateOptions { it.copy(trimStart = v) } },
                        label = { Text("Start 1:30") }, singleLine = true, isError = !isValidTime(o.trimStart), modifier = Modifier.weight(1f))
                    OutlinedTextField(o.trimEnd, { v -> vm.updateOptions { it.copy(trimEnd = v) } },
                        label = { Text("End 2:45") }, singleLine = true, isError = !isValidTime(o.trimEnd), modifier = Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val pulse = rememberInfiniteTransition(label = "pulse")
        val scale by pulse.animateFloat(1f, 1.03f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s")
        GradientButton(
            if (o.mode == Mode.VIDEO) "⬇️  Download video" else "⬇️  Download ${o.audioFormat.uppercase()}",
            Modifier.fillMaxWidth().height(56.dp).scale(scale),
        ) { vm.download() }
    }
}

@Composable
private fun JobCard(job: JobUi, onCancel: () -> Unit, onPlay: () -> Unit, onShare: () -> Unit) {
    val running = job.state == WorkInfo.State.RUNNING || job.state == WorkInfo.State.ENQUEUED || job.state == WorkInfo.State.BLOCKED
    val done = job.state == WorkInfo.State.SUCCEEDED && job.fileUri != null
    GlowCard(padding = 12.dp, modifier = if (done) Modifier.clickable(onClick = onPlay) else Modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Thumbnail(job.thumbnail, Modifier.width(110.dp)) {
                if (done) PlayBubble(Modifier.align(Alignment.Center), small = true, onClick = onPlay)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(job.title.ifBlank { "Download" }, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                when {
                    running -> {
                        val p = if (job.progress in 0f..100f) job.progress / 100f else null
                        GradientProgress(p)
                        Spacer(Modifier.height(4.dp))
                        val eta = if (job.eta > 0) " · ${formatDuration(job.eta)} left" else ""
                        Text(if (p != null) "${job.progress.toInt()}%$eta" else "Getting ready…",
                            style = MaterialTheme.typography.bodySmall, color = Brand.Cyan)
                    }
                    done -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, null, tint = Brand.Green, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Saved — tap to play", color = Brand.Green, style = MaterialTheme.typography.bodySmall)
                    }
                    job.state == WorkInfo.State.FAILED -> Text(job.error ?: "Failed", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall, maxLines = 4)
                    else -> Text("Cancelled", style = MaterialTheme.typography.bodySmall)
                }
            }
            if (running) IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel") }
            else if (done) IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share", tint = Brand.Pink) }
        }
    }
}

@Composable
private fun ReadySheet(job: JobUi, onPlay: () -> Unit, onShare: () -> Unit, onOpenWith: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp).navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🎉", fontSize = 44.sp)
        Text("Download ready!", fontSize = 22.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(14.dp))
        Thumbnail(job.thumbnail, Modifier.fillMaxWidth(), corner = 20) {
            PlayBubble(Modifier.align(Alignment.Center), onClick = onPlay)
        }
        Spacer(Modifier.height(10.dp))
        Text(job.title, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(16.dp))
        GradientButton("▶  Play now", Modifier.fillMaxWidth().height(54.dp), onClick = onPlay)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GradientButton("Open with…", Modifier.weight(1f), brush = Brush.horizontalGradient(listOf(Brand.Violet, Brand.Cyan)), onClick = onOpenWith)
            GradientButton("Share", Modifier.weight(1f), brush = Brush.horizontalGradient(listOf(Brand.Amber, Brand.Pink)), onClick = onShare)
        }
    }
}

/* ---------------------------------------------------------------- library tab */

@Composable
private fun LibraryTab(history: List<HistoryItem>, vm: MainViewModel) {
    val ctx = LocalContext.current
    if (history.isEmpty()) {
        Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("📭", fontSize = 56.sp)
            Text("Nothing here yet", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text("Your downloads will show up here, ready to play.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        return
    }
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(history, key = { it.id }) { h ->
            val (kind, color, playable) = when {
                h.mime.startsWith("audio") -> Triple("AUDIO", Brand.Amber, true)
                h.mime.startsWith("image") -> Triple("PHOTO", Brand.Cyan, false)
                else -> Triple("VIDEO", Brand.Violet, true)
            }
            val open = { if (playable) vm.play(h.toPlayItem()) else openExternal(ctx, h.fileUri, h.mime) }
            GlowCard(padding = 12.dp, modifier = Modifier.clickable(onClick = open)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Thumbnail(h.thumbnail, Modifier.width(110.dp)) {
                        if (playable) PlayBubble(Modifier.align(Alignment.Center), small = true, onClick = open)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(kind, color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Black,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 6.dp, vertical = 2.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("${formatBytes(h.size)} · ${df.format(Date(h.time))}", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                    }
                    Column {
                        IconButton(onClick = { shareFile(ctx, h.fileUri, h.mime) }) { Icon(Icons.Default.Share, "Share", tint = Brand.Pink) }
                        IconButton(onClick = { vm.removeHistory(h.id) }) { Icon(Icons.Default.Delete, "Remove", tint = Color(0xFF9A92C2)) }
                    }
                }
            }
        }
    }
}

/* ---------------------------------------------------------------- building blocks */

@Composable
private fun GlowCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(Brand.Surface)
            .border(1.dp, Brush.linearGradient(listOf(Brand.Violet.copy(alpha = 0.7f), Brand.Pink.copy(alpha = 0.3f), Color.Transparent)), MaterialTheme.shapes.large)
            .then(modifier)
            .padding(padding),
    ) { content() }
}

@Composable
fun GradientButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, brush: Brush = Brand.gradientH, onClick: () -> Unit) {
    Box(
        modifier.height(48.dp).clip(RoundedCornerShape(50))
            .background(if (enabled) brush else Brush.horizontalGradient(listOf(Brand.SurfaceHigh, Brand.SurfaceHigh)))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = if (enabled) Color.White else Color(0xFF7A7399), fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun PlayBubble(modifier: Modifier, small: Boolean = false, onClick: () -> Unit) {
    val pulse = rememberInfiniteTransition(label = "play")
    val s by pulse.animateFloat(1f, 1.1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "ps")
    Box(
        modifier.size(if (small) 38.dp else 68.dp).scale(if (small) 1f else s).clip(CircleShape)
            .background(Brand.gradient).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(if (small) 24.dp else 40.dp))
    }
}

@Composable
private fun Badge(text: String, brush: Brush, modifier: Modifier) {
    Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        modifier = modifier.clip(RoundedCornerShape(8.dp)).background(brush).padding(horizontal = 8.dp, vertical = 3.dp))
}

@Composable
private fun SitePill(name: String) {
    Text(name, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Brand.siteColor(name)).padding(horizontal = 12.dp, vertical = 5.dp))
}

@Composable
private fun ModeTile(emoji: String, label: String, selected: Boolean, brush: Brush, modifier: Modifier, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (selected) 1f else 0f, label = "tile")
    Box(
        modifier.height(76.dp).clip(MaterialTheme.shapes.medium).background(Brand.SurfaceHigh).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize().background(brush, alpha = alpha))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(emoji, fontSize = 24.sp)
            Text(label, color = Color.White, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ColorChip(label: String, selected: Boolean, color: Color, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(label, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = color, selectedLabelColor = if (color == Brand.Amber) Color.Black else Color.White,
            containerColor = Brand.SurfaceHigh, labelColor = Color(0xFFD6D0F5),
        ),
        border = null,
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onChange(!checked) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Brand.Pink, checkedThumbColor = Color.White))
    }
}

@Composable
private fun GradientProgress(progress: Float?) {
    val anim by animateFloatAsState(progress ?: 0f, tween(500), label = "prog")
    val shimmer = rememberInfiniteTransition(label = "indet")
    val x by shimmer.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "x")
    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(50)).background(Brand.SurfaceHigh)) {
        if (progress != null) {
            Box(Modifier.fillMaxWidth(anim.coerceIn(0.02f, 1f)).height(10.dp).clip(RoundedCornerShape(50)).background(Brand.gradientH))
        } else {
            Box(Modifier.padding(start = (x * 140).dp).width(60.dp).height(10.dp).clip(RoundedCornerShape(50)).background(Brand.gradientH))
        }
    }
}

@Composable
private fun LoadingCard() {
    val t = rememberInfiniteTransition(label = "shimmer")
    val a by t.animateFloat(0.25f, 0.6f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a")
    GlowCard(padding = 0.dp) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Brand.Violet.copy(alpha = a)), contentAlignment = Alignment.Center) {
            Text("Fetching video info…", color = Color.White, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth(0.8f).height(16.dp).clip(RoundedCornerShape(8.dp)).background(Brand.SurfaceHigh))
            Box(Modifier.fillMaxWidth(0.4f).height(12.dp).clip(RoundedCornerShape(8.dp)).background(Brand.Pink.copy(alpha = a)))
        }
    }
}

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SectionTitle(text: String) = Text(text, fontSize = 18.sp, fontWeight = FontWeight.Black)

/** 16:9 rounded thumbnail; [overlay] draws on top (e.g. a play button). */
@Composable
fun Thumbnail(url: String, modifier: Modifier = Modifier, corner: Int = 12, overlay: @Composable BoxScope.() -> Unit = {}) {
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(corner.dp)).background(Brush.linearGradient(listOf(Brand.Violet, Brand.Pink)))) {
        if (url.isNotBlank()) AsyncImage(url, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text("🎞️", fontSize = 26.sp, modifier = Modifier.align(Alignment.Center))
        overlay()
    }
}

/* ---------------------------------------------------------------- intents */

private fun openExternal(ctx: Context, uri: String, mime: String?) {
    runCatching {
        val view = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(view, "Open with").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun shareFile(ctx: Context, uri: String, mime: String) {
    runCatching {
        val send = Intent(Intent.ACTION_SEND).setType(mime)
            .putExtra(Intent.EXTRA_STREAM, Uri.parse(uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
