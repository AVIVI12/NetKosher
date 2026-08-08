package com.netkosher.data

import android.content.Context
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppRepository(context: Context) {

    private val prefs = context.getSharedPreferences("netkosher_data", Context.MODE_PRIVATE)

    private val _history = MutableLiveData<List<HistoryItem>>(emptyList())
    val history: LiveData<List<HistoryItem>> = _history

    private val _downloads = MutableLiveData<List<DownloadItem>>(emptyList())
    val downloads: LiveData<List<DownloadItem>> = _downloads

    init {
        _history.value = loadHistory()
        _downloads.value = loadDownloads()
    }

    suspend fun addHistoryItem(title: String, url: String) {
        withContext(Dispatchers.IO) {
            val current = _history.value.orEmpty().toMutableList()
            if (current.isNotEmpty() && current[0].url == url) return@withContext
            current.add(0, HistoryItem(System.currentTimeMillis(), title, url))
            if (current.size > 500) current.removeAt(current.lastIndex)
            _history.postValue(current)
            saveHistory(current)
        }
    }

    suspend fun clearHistory() {
        withContext(Dispatchers.IO) {
            _history.postValue(emptyList())
            prefs.edit().remove(KEY_HISTORY).apply()
        }
    }

    suspend fun removeHistoryItem(timestamp: Long) {
        withContext(Dispatchers.IO) {
            val updated = _history.value.orEmpty().filterNot { it.timestamp == timestamp }
            _history.postValue(updated)
            saveHistory(updated)
        }
    }

    suspend fun addDownload(fileName: String, url: String, filePath: String, mimeType: String) {
        withContext(Dispatchers.IO) {
            val current = _downloads.value.orEmpty().toMutableList()
            current.add(0, DownloadItem(System.currentTimeMillis(), fileName, url, filePath, mimeType))
            _downloads.postValue(current)
            saveDownloads(current)
        }
    }

    suspend fun removeDownload(timestamp: Long) {
        withContext(Dispatchers.IO) {
            val updated = _downloads.value.orEmpty().filterNot { it.timestamp == timestamp }
            _downloads.postValue(updated)
            saveDownloads(updated)
        }
    }

    private fun loadHistory(): List<HistoryItem> {
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryItem(o.getLong("timestamp"), o.getString("title"), o.getString("url"))
            }
        } catch (e: Exception) { emptyList() }
    }

    private fun saveHistory(items: List<HistoryItem>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(JSONObject().apply {
                put("timestamp", item.timestamp)
                put("title", item.title)
                put("url", item.url)
            })
        }
        prefs.edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    private fun loadDownloads(): List<DownloadItem> {
        val json = prefs.getString(KEY_DOWNLOADS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                DownloadItem(
                    o.getLong("timestamp"),
                    o.getString("fileName"),
                    o.getString("url"),
                    o.getString("filePath"),
                    o.getString("mimeType")
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    private fun saveDownloads(items: List<DownloadItem>) {
        val arr = JSONArray()
        for (item in items) {
            arr.put(JSONObject().apply {
                put("timestamp", item.timestamp)
                put("fileName", item.fileName)
                put("url", item.url)
                put("filePath", item.filePath)
                put("mimeType", item.mimeType)
            })
        }
        prefs.edit().putString(KEY_DOWNLOADS, arr.toString()).apply()
    }

    fun formatDate(timestamp: Long, language: String): String {
        val locale = when (language) {
            LocaleManager.LANG_HEBREW -> Locale("he", "IL")
            LocaleManager.LANG_YIDDISH -> Locale("yi", "IL")
            else -> Locale("en", "US")
        }
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm", locale)
        return fmt.format(Date(timestamp))
    }

    // --- Tabs ---
    fun loadTabs(): List<TabItem> {
        val json = prefs.getString(KEY_TABS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                TabItem(
                    o.getLong("id"),
                    o.optString("title", ""),
                    o.optString("url", ""),
                    if (o.isNull("faviconUrl")) null else o.optString("faviconUrl", null),
                    if (o.isNull("thumbnailPath")) null else o.optString("thumbnailPath", null)
                )
            }
        } catch (e: Exception) { emptyList() }
    }

    fun saveTabs(tabs: List<TabItem>) {
        val arr = JSONArray()
        for (tab in tabs) {
            arr.put(JSONObject().apply {
                put("id", tab.id)
                put("title", tab.title)
                put("url", tab.url)
                put("faviconUrl", tab.faviconUrl)
                put("thumbnailPath", tab.thumbnailPath)
            })
        }
        prefs.edit().putString(KEY_TABS, arr.toString()).apply()
    }

    fun saveActiveTabId(id: Long) {
        prefs.edit().putLong(KEY_ACTIVE_TAB, id).apply()
    }

    fun loadActiveTabId(): Long {
        return prefs.getLong(KEY_ACTIVE_TAB, -1L)
    }

    companion object {
        private const val KEY_HISTORY = "history_json"
        private const val KEY_DOWNLOADS = "downloads_json"
        private const val KEY_TABS = "tabs_json"
        private const val KEY_ACTIVE_TAB = "active_tab_id"
    }
}

data class HistoryItem(
    val timestamp: Long,
    val title: String,
    val url: String
)

data class DownloadItem(
    val timestamp: Long,
    val fileName: String,
    val url: String,
    val filePath: String,
    val mimeType: String
)

data class TabItem(
    val id: Long,
    val title: String,
    val url: String,
    val faviconUrl: String? = null,
    val thumbnailPath: String? = null
)
