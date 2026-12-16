package maro.minimal.browser

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryEntry(val url: String, val title: String, val at: Long)

data class Bookmark(val url: String, val title: String, val at: Long)

enum class SearchEngine(val title: String, val url: String) {
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q="),
    Google("Google", "https://www.google.com/search?q="),
    Bing("Bing", "https://www.bing.com/search?q="),
    Brave("Brave", "https://search.brave.com/search?q="),
}

enum class ThemeChoice { System, Light, Dark }

/**
 * What the browser remembers between launches: history, bookmarks and the three settings.
 *
 * Plain JSON files rather than a database: the collections are small, they are read once at
 * start, and a file is something he can be told about and can delete. Private tabs never
 * reach this class.
 */
object Store {

    private const val MAX_HISTORY = 1000

    val history = mutableStateListOf<HistoryEntry>()
    val bookmarks = mutableStateListOf<Bookmark>()

    var searchEngine by mutableStateOf(SearchEngine.DuckDuckGo)
        private set
    var homepage by mutableStateOf("")
        private set
    var theme by mutableStateOf(ThemeChoice.System)
        private set
    var lockEnabled by mutableStateOf(false)
        private set
    var wipeOnExit by mutableStateOf(false)
        private set
    var dataSaver by mutableStateOf(false)
        private set

    /** Sites he has excused from the data saver. */
    val dataSaverExceptions = mutableStateListOf<String>()

    private var dir: File? = null

    fun init(context: Context) {
        val root = File(context.filesDir, "store").apply { mkdirs() }
        if (dir?.absolutePath == root.absolutePath) return
        dir = root
        runCatching { readHistory(File(root, "history.json")) }
        runCatching { readBookmarks(File(root, "bookmarks.json")) }
        runCatching {
            val settings = JSONObject(File(root, "settings.json").readText())
            searchEngine = SearchEngine.entries.firstOrNull { it.name == settings.optString("engine") }
                ?: SearchEngine.DuckDuckGo
            homepage = settings.optString("homepage", "")
            theme = ThemeChoice.entries.firstOrNull { it.name == settings.optString("theme") }
                ?: ThemeChoice.System
            lockEnabled = settings.optBoolean("lock", false)
            wipeOnExit = settings.optBoolean("wipe", false)
            dataSaver = settings.optBoolean("dataSaver", false)
            settings.optJSONArray("dataSaverSites")?.let { array ->
                for (i in 0 until array.length()) {
                    array.optString(i).takeIf { it.isNotBlank() }?.let { dataSaverExceptions.add(it) }
                }
            }
        }
    }

    // ---- history ----

    fun addHistory(context: Context, url: String, title: String) {
        if (!Urls.isWeb(url)) return
        val entry = HistoryEntry(url, title.ifBlank { Urls.display(url) }, System.currentTimeMillis())
        history.removeAll { it.url == url }
        history.add(0, entry)
        while (history.size > MAX_HISTORY) history.removeAt(history.size - 1)
        write(context, "history.json", historyArray())
    }

    fun removeHistory(context: Context, url: String) {
        history.removeAll { it.url == url }
        write(context, "history.json", historyArray())
    }

    fun clearHistory(context: Context) {
        history.clear()
        write(context, "history.json", JSONArray())
    }

    fun searchHistory(query: String): List<HistoryEntry> {
        if (query.isBlank()) return history.toList()
        val q = query.lowercase()
        return history.filter { it.url.lowercase().contains(q) || it.title.lowercase().contains(q) }
    }

    // ---- bookmarks ----

    fun isBookmarked(url: String): Boolean = bookmarks.any { it.url == url }

    fun toggleBookmark(context: Context, url: String, title: String): Boolean {
        val existing = bookmarks.indexOfFirst { it.url == url }
        return if (existing >= 0) {
            bookmarks.removeAt(existing)
            write(context, "bookmarks.json", bookmarksArray())
            false
        } else {
            bookmarks.add(0, Bookmark(url, title.ifBlank { Urls.display(url) }, System.currentTimeMillis()))
            write(context, "bookmarks.json", bookmarksArray())
            true
        }
    }

    fun removeBookmark(context: Context, url: String) {
        bookmarks.removeAll { it.url == url }
        write(context, "bookmarks.json", bookmarksArray())
    }

    fun clearBookmarks(context: Context) {
        bookmarks.clear()
        write(context, "bookmarks.json", JSONArray())
    }

    fun searchBookmarks(query: String): List<Bookmark> {
        if (query.isBlank()) return bookmarks.toList()
        val q = query.lowercase()
        return bookmarks.filter { it.url.lowercase().contains(q) || it.title.lowercase().contains(q) }
    }

    // ---- settings ----

    fun setSearchEngine(context: Context, engine: SearchEngine) {
        searchEngine = engine
        saveSettings(context)
    }

    fun setHomepage(context: Context, value: String) {
        homepage = value.trim()
        saveSettings(context)
    }

    fun setTheme(context: Context, value: ThemeChoice) {
        theme = value
        saveSettings(context)
    }

    fun setLock(context: Context, value: Boolean) {
        lockEnabled = value
        saveSettings(context)
    }

    fun setWipeOnExit(context: Context, value: Boolean) {
        wipeOnExit = value
        saveSettings(context)
    }

    fun setDataSaver(context: Context, value: Boolean) {
        dataSaver = value
        saveSettings(context)
    }

    fun toggleDataSaverException(context: Context, host: String) {
        if (host.isBlank()) return
        if (!dataSaverExceptions.remove(host)) dataSaverExceptions.add(host)
        saveSettings(context)
    }

    fun dataSaverAllows(host: String): Boolean =
        dataSaverExceptions.any { it == host || host.endsWith("." + it) }

    private fun saveSettings(context: Context) {
        val json = JSONObject()
            .put("engine", searchEngine.name)
            .put("homepage", homepage)
            .put("theme", theme.name)
            .put("lock", lockEnabled)
            .put("wipe", wipeOnExit)
            .put("dataSaver", dataSaver)
            .put("dataSaverSites", JSONArray().apply { dataSaverExceptions.forEach { put(it) } })
        write(context, "settings.json", json)
    }

    /** Everything a "clear browsing data" needs, in one place. */
    fun clearEverything(context: Context) {
        clearHistory(context)
        clearBookmarks(context)
    }

    // ---- files ----

    private fun write(context: Context, name: String, value: Any) {
        val root = dir ?: return
        runCatching { File(root, name).writeText(value.toString()) }
    }

    private fun historyArray(): JSONArray = JSONArray().apply {
        history.forEach { put(JSONObject().put("url", it.url).put("title", it.title).put("at", it.at)) }
    }

    private fun bookmarksArray(): JSONArray = JSONArray().apply {
        bookmarks.forEach { put(JSONObject().put("url", it.url).put("title", it.title).put("at", it.at)) }
    }

    private fun readHistory(file: File) {
        if (!file.exists()) return
        val array = JSONArray(file.readText())
        history.clear()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            history.add(HistoryEntry(o.optString("url"), o.optString("title"), o.optLong("at")))
        }
    }

    private fun readBookmarks(file: File) {
        if (!file.exists()) return
        val array = JSONArray(file.readText())
        bookmarks.clear()
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            bookmarks.add(Bookmark(o.optString("url"), o.optString("title"), o.optLong("at")))
        }
    }
}
