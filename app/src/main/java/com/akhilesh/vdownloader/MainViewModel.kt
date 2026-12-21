package com.akhilesh.vdownloader

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class UiState(
    val url: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val preview: MediaPreview? = null,
    val options: DownloadOptions = DownloadOptions(),
    val message: String? = null,
    val updating: Boolean = false,
    val needsLogin: Boolean = false,
    val signedIn: Boolean = false,
)

/** A download card, built from WorkManager state. */
data class JobUi(
    val id: UUID,
    val title: String,
    val thumbnail: String,
    val state: WorkInfo.State,
    val progress: Float,
    val eta: Long,
    val line: String,
    val error: String?,
    val fileUri: String?,
    val mime: String?,
    val time: Long,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val wm = WorkManager.getInstance(app)

    val state = MutableStateFlow(UiState(signedIn = CookieStore.has(app)))
    val history: StateFlow<List<HistoryItem>> = HistoryStore.items

    val jobs: StateFlow<List<JobUi>> = wm.getWorkInfosByTagFlow(DownloadWorker.TAG)
        .map { list -> list.map(::toJobUi).sortedByDescending { it.time } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private fun toJobUi(w: WorkInfo): JobUi {
        fun tag(prefix: String) = w.tags.firstOrNull { it.startsWith(prefix) }?.removePrefix(prefix).orEmpty()
        return JobUi(
            id = w.id,
            title = tag("t:"),
            thumbnail = tag("i:"),
            state = w.state,
            progress = w.progress.getFloat(DownloadWorker.KEY_PROGRESS, -1f),
            eta = w.progress.getLong(DownloadWorker.KEY_ETA, -1L),
            line = w.progress.getString(DownloadWorker.KEY_LINE).orEmpty(),
            error = w.outputData.getString(DownloadWorker.KEY_ERROR),
            fileUri = w.outputData.getString(DownloadWorker.KEY_URI),
            mime = w.outputData.getString(DownloadWorker.KEY_MIME),
            time = tag("ts:").toLongOrNull() ?: 0L,
        )
    }

    fun setUrl(u: String) = state.update { it.copy(url = u, error = null, needsLogin = false) }

    fun onLoginResult(ok: Boolean) {
        val signed = CookieStore.has(getApplication())
        state.update { it.copy(signedIn = signed, message = if (ok) "Signed in. Trying again…" else null) }
        if (ok && state.value.url.isNotBlank()) preview()
    }

    fun signOut() {
        CookieStore.clear(getApplication())
        state.update { it.copy(signedIn = false, message = "Signed out of Instagram") }
    }

    fun updateOptions(f: (DownloadOptions) -> DownloadOptions) =
        state.update { it.copy(options = f(it.options)) }

    fun onSharedText(text: String) {
        val url = Regex("""https?://\S+""").find(text)?.value ?: return
        setUrl(url)
        preview()
    }

    fun preview() {
        val url = Engine.cleanUrl(state.value.url)
        if (!url.startsWith("http")) {
            state.update { it.copy(error = "Paste a valid link (starting with http)") }
            return
        }
        state.update { it.copy(url = url, loading = true, error = null, needsLogin = false, preview = null) }
        viewModelScope.launch {
            try {
                val p = Engine.fetchPreview(getApplication(), url)
                state.update {
                    it.copy(
                        loading = false, preview = p,
                        options = it.options.copy(
                            url = url, title = p.title, thumbnail = p.thumbnail,
                            height = null, playlist = false, trimStart = "", trimEnd = "",
                        ),
                    )
                }
            } catch (e: Exception) {
                val login = Engine.needsLogin(e)
                state.update {
                    it.copy(
                        loading = false, needsLogin = login,
                        error = if (login && !it.signedIn) "Instagram wants you to be signed in before it shares this post."
                        else if (login) "Instagram refused even with your account (rate limit or private post). Wait a bit and try again, or sign in again."
                        else Engine.friendlyError(e),
                    )
                }
            }
        }
    }

    fun download() {
        val o = state.value.options
        if (o.url.isBlank()) return
        if (!isValidTime(o.trimStart) || !isValidTime(o.trimEnd)) {
            state.update { it.copy(error = "Trim times must look like 90, 1:30 or 1:02:30") }
            return
        }
        val req = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(o.toData())
            .addTag(DownloadWorker.TAG)
            .addTag("t:" + o.title.take(200))
            .addTag("i:" + o.thumbnail)
            .addTag("ts:" + System.currentTimeMillis())
            .build()
        wm.enqueue(req)
        state.update { it.copy(message = "Download started") }
    }

    fun cancel(id: UUID) {
        Engine.cancel(id.toString())
        wm.cancelWorkById(id)
    }

    fun clearFinished() = wm.pruneWork()

    fun removeHistory(id: String) = HistoryStore.remove(id)
    fun clearHistory() = HistoryStore.clear()

    fun updateEngine() {
        state.update { it.copy(updating = true, message = "Updating download engine…") }
        viewModelScope.launch {
            val msg = runCatching { Engine.update(getApplication()) }
                .getOrElse { "Update failed: " + Engine.friendlyError(it) }
            state.update { it.copy(updating = false, message = msg) }
        }
    }

    fun messageShown() = state.update { it.copy(message = null) }
}
