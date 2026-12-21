package com.akhilesh.vdownloader

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val id: String,
    val title: String,
    val thumbnail: String,
    val sourceUrl: String,
    val fileUri: String,
    val mime: String,
    val fileName: String,
    val size: Long,
    val time: Long,
)

/** Small download history kept on the phone (last 300 items). */
object HistoryStore {
    private lateinit var prefs: SharedPreferences
    private val _items = MutableStateFlow<List<HistoryItem>>(emptyList())
    val items: StateFlow<List<HistoryItem>> = _items

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("history", Context.MODE_PRIVATE)
        _items.value = load()
    }

    @Synchronized
    fun add(item: HistoryItem) {
        _items.value = (listOf(item) + _items.value).take(300)
        persist()
    }

    @Synchronized
    fun remove(id: String) {
        _items.value = _items.value.filterNot { it.id == id }
        persist()
    }

    @Synchronized
    fun clear() {
        _items.value = emptyList()
        persist()
    }

    private fun persist() {
        val arr = JSONArray()
        _items.value.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("title", it.title); put("thumbnail", it.thumbnail)
                put("sourceUrl", it.sourceUrl); put("fileUri", it.fileUri); put("mime", it.mime)
                put("fileName", it.fileName); put("size", it.size); put("time", it.time)
            })
        }
        prefs.edit().putString("items", arr.toString()).apply()
    }

    private fun load(): List<HistoryItem> = runCatching {
        val arr = JSONArray(prefs.getString("items", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            HistoryItem(
                o.optString("id"), o.optString("title"), o.optString("thumbnail"),
                o.optString("sourceUrl"), o.optString("fileUri"), o.optString("mime"),
                o.optString("fileName"), o.optLong("size"), o.optLong("time"),
            )
        }
    }.getOrDefault(emptyList())
}
