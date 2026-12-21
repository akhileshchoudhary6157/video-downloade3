package com.akhilesh.vdownloader.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.work.WorkInfo
import coil.compose.AsyncImage
import com.akhilesh.vdownloader.DownloadOptions
import com.akhilesh.vdownloader.HistoryItem
import com.akhilesh.vdownloader.JobUi
import com.akhilesh.vdownloader.LoginActivity
import com.akhilesh.vdownloader.MainViewModel
import com.akhilesh.vdownloader.MediaPreview
import com.akhilesh.vdownloader.Mode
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
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val ctx = LocalContext.current
    val loginLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        vm.onLoginResult(r.resultCode == Activity.RESULT_OK)
    }
    val openLogin = { loginLauncher.launch(Intent(ctx, LoginActivity::class.java)) }

    LaunchedEffect(ui.message) {
        ui.message?.let { snackbar.showSnackbar(it); vm.messageShown() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("VDownloader", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Menu") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (ui.updating) "Updating engine…" else "Update download engine") },
                            enabled = !ui.updating,
                            onClick = { menu = false; vm.updateEngine() },
                        )
                        DropdownMenuItem(
                            text = { Text(if (ui.signedIn) "Sign out of Instagram" else "Sign in to Instagram") },
                            onClick = { menu = false; if (ui.signedIn) vm.signOut() else openLogin() },
                        )
                        DropdownMenuItem(text = { Text("Clear finished downloads") }, onClick = { menu = false; vm.clearFinished() })
                        DropdownMenuItem(text = { Text("Clear history") }, onClick = { menu = false; vm.clearHistory() })
                    }
                },
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Home, null) }, label = { Text("Download") })
                NavigationBarItem(selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.List, null) }, label = { Text("History (${history.size})") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (tab == 0) DownloadTab(vm, ui.url, ui.loading, ui.error, ui.needsLogin, ui.preview, ui.options, jobs, openLogin)
            else HistoryTab(history, vm::removeHistory)
        }
    }
}

@Composable
private fun DownloadTab(
    vm: MainViewModel,
    url: String,
    loading: Boolean,
    error: String?,
    needsLogin: Boolean,
    preview: MediaPreview?,
    options: DownloadOptions,
    jobs: List<JobUi>,
    openLogin: () -> Unit,
) {
    val ctx = LocalContext.current
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            OutlinedTextField(
                value = url,
                onValueChange = vm::setUrl,
                label = { Text("YouTube, Instagram or any video link") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { vm.preview() }),
                trailingIcon = {
                    if (url.isNotEmpty()) IconButton(onClick = { vm.setUrl("") }) { Icon(Icons.Default.Clear, "Clear") }
                },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val clip = ctx.getSystemService(ClipboardManager::class.java)
                    val text = clip.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                    if (text.isNotBlank()) vm.onSharedText(text)
                }) { Text("Paste & preview") }
                Button(onClick = vm::preview, enabled = !loading && url.isNotBlank()) { Text("Preview") }
            }
            Text(
                "Tip: in YouTube or Instagram tap Share → VDownloader",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (loading) item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text("Reading link… (first start can take ~10 s)")
            }
        }

        if (error != null) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(Modifier.padding(12.dp)) {
                    Text(error, color = MaterialTheme.colorScheme.onErrorContainer)
                    if (needsLogin) {
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = openLogin) { Text("Sign in to Instagram") }
                        Text(
                            "You sign in on Instagram's own page inside the app. Your session stays on this phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }

        if (preview != null) {
            item { PreviewCard(preview) }
            item { OptionsCard(preview, options, vm) }
        }

        if (jobs.isNotEmpty()) {
            item { Text("Downloads", style = MaterialTheme.typography.titleMedium) }
            items(jobs, key = { it.id }) { job -> JobCard(job, onCancel = { vm.cancel(job.id) }, ctx = ctx) }
        }
    }
}

@Composable
private fun PreviewCard(p: MediaPreview) {
    Card {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black)) {
            if (p.thumbnail.isNotBlank()) {
                AsyncImage(
                    model = p.thumbnail, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                )
            }
            val badge = if (p.isPlaylist) "Playlist · ${p.playlistCount}" else formatDuration(p.durationSec)
            if (badge.isNotBlank()) {
                Text(
                    badge, color = Color.White, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        .clip(RoundedCornerShape(4.dp)).background(Color(0xCC000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        Column(Modifier.padding(12.dp)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val sub = listOf(p.uploader, p.site).filter { it.isNotBlank() }.joinToString(" · ")
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun OptionsCard(p: MediaPreview, o: DownloadOptions, vm: MainViewModel) {
    var showTrim by remember { mutableStateOf(false) }
    Card {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                Mode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = o.mode == m,
                        onClick = { vm.updateOptions { it.copy(mode = m) } },
                        shape = SegmentedButtonDefaults.itemShape(i, Mode.entries.size),
                    ) { Text(if (m == Mode.VIDEO) "Video" else "Audio only") }
                }
            }

            if (o.mode == Mode.VIDEO) {
                Text("Quality", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.qualities.forEach { q ->
                        val size = formatBytes(q.approxBytes)
                        FilterChip(
                            selected = o.height == q.height,
                            onClick = { vm.updateOptions { it.copy(height = q.height) } },
                            label = { Text(if (size.isBlank()) q.label else "${q.label} · ~$size") },
                        )
                    }
                }
                SwitchRow("Prefer H.264 (plays on every phone)", o.preferH264) { v -> vm.updateOptions { it.copy(preferH264 = v) } }
                SwitchRow("Embed English subtitles", o.subtitles) { v -> vm.updateOptions { it.copy(subtitles = v) } }
            } else {
                Text("Format", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("mp3", "m4a", "opus").forEach { f ->
                        FilterChip(selected = o.audioFormat == f, onClick = { vm.updateOptions { it.copy(audioFormat = f) } },
                            label = { Text(f.uppercase()) })
                    }
                }
                Text("Bitrate", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("0" to "Best", "192K" to "192 kbps", "128K" to "128 kbps").forEach { (v, label) ->
                        FilterChip(selected = o.audioQuality == v, onClick = { vm.updateOptions { it.copy(audioQuality = v) } },
                            label = { Text(label) })
                    }
                }
                formatBytes(p.audioApproxBytes).takeIf { it.isNotBlank() }?.let {
                    Text("About $it", style = MaterialTheme.typography.bodySmall)
                }
            }

            if (p.isPlaylist) {
                SwitchRow("Download the whole playlist (${p.playlistCount})", o.playlist) { v -> vm.updateOptions { it.copy(playlist = v) } }
            }

            TextButton(onClick = { showTrim = !showTrim }) {
                Text(if (showTrim) "Hide trim" else "Trim a clip (optional)")
            }
            if (showTrim) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = o.trimStart, onValueChange = { v -> vm.updateOptions { it.copy(trimStart = v) } },
                        label = { Text("Start (1:30)") }, singleLine = true, isError = !isValidTime(o.trimStart),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedTextField(
                        value = o.trimEnd, onValueChange = { v -> vm.updateOptions { it.copy(trimEnd = v) } },
                        label = { Text("End (2:45)") }, singleLine = true, isError = !isValidTime(o.trimEnd),
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Button(onClick = vm::download, modifier = Modifier.fillMaxWidth()) {
                Text(if (o.mode == Mode.VIDEO) "Download video" else "Download ${o.audioFormat.uppercase()}")
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }, verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun JobCard(job: JobUi, onCancel: () -> Unit, ctx: Context) {
    Card {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Thumb(job.thumbnail)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(job.title.ifBlank { "Download" }, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                when (job.state) {
                    WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> {
                        if (job.progress in 0f..100f) {
                            LinearProgressIndicator(progress = { job.progress / 100f }, modifier = Modifier.fillMaxWidth())
                            val eta = if (job.eta > 0) " · ${formatDuration(job.eta)} left" else ""
                            Text("${job.progress.toInt()}%$eta", style = MaterialTheme.typography.bodySmall)
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text(if (job.state == WorkInfo.State.RUNNING) "Starting…" else "Waiting…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    WorkInfo.State.SUCCEEDED -> Text("Saved ✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
                    WorkInfo.State.FAILED -> Text(job.error ?: "Failed", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                    WorkInfo.State.CANCELLED -> Text("Cancelled", style = MaterialTheme.typography.bodySmall)
                }
            }
            when (job.state) {
                WorkInfo.State.RUNNING, WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED ->
                    IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel") }
                WorkInfo.State.SUCCEEDED -> if (job.fileUri != null) {
                    IconButton(onClick = { openFile(ctx, job.fileUri, job.mime) }) { Icon(Icons.Default.PlayArrow, "Open") }
                }
                else -> {}
            }
        }
    }
}

@Composable
private fun HistoryTab(history: List<HistoryItem>, onRemove: (String) -> Unit) {
    val ctx = LocalContext.current
    if (history.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Nothing downloaded yet", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(history, key = { it.id }) { h ->
            Card(Modifier.fillMaxWidth().clickable { openFile(ctx, h.fileUri, h.mime) }) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Thumb(h.thumbnail)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        val kind = if (h.mime.startsWith("audio")) "Audio" else "Video"
                        Text("$kind · ${formatBytes(h.size)} · ${df.format(Date(h.time))}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { shareFile(ctx, h.fileUri, h.mime) }) { Icon(Icons.Default.Share, "Share") }
                    IconButton(onClick = { onRemove(h.id) }) { Icon(Icons.Default.Delete, "Remove from history") }
                }
            }
        }
    }
}

@Composable
private fun Thumb(url: String) {
    Box(Modifier.size(width = 96.dp, height = 54.dp).clip(RoundedCornerShape(6.dp)).background(Color.DarkGray)) {
        if (url.isNotBlank()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

private fun openFile(ctx: Context, uri: String, mime: String?) {
    runCatching {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(uri), mime ?: "*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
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
