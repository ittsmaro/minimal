package maro.minimal.browser

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import maro.minimal.R

/**
 * Holds the tabs and the three UI states. One source of truth for what back does, so the
 * activity never double-pops and never exits from a nested screen.
 */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    enum class Mode { Browsing, Address, Tabs }

    data class Recent(val title: String, val url: String)

    val tabs = mutableStateListOf<BrowserTab>()

    var activeId by mutableStateOf("")
        private set

    var mode by mutableStateOf(Mode.Browsing)
        private set

    var address by mutableStateOf("")
        private set

    val recents = mutableStateListOf<Recent>()

    private var seq = 0

    init {
        viewModelScope.launch {
            Blocklist.load(getApplication())
            Filters.load(getApplication())
        }
        newTab()
    }

    val active: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeId }

    // ---- tabs ----

    fun newTab(url: String? = null) {
        val tab = BrowserTab("tab-${++seq}", getApplication(), ::openExternal)
        tabs.add(tab)
        activeId = tab.id
        mode = Mode.Browsing
        if (!url.isNullOrBlank()) loadWhenReady(tab, url)
    }

    fun selectTab(id: String) {
        activeId = id
        mode = Mode.Browsing
    }

    fun closeTab(id: String) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val tab = tabs.removeAt(index)
        tab.destroy()
        if (tabs.isEmpty()) {
            newTab()
            return
        }
        if (activeId == id) activeId = tabs[index.coerceAtMost(tabs.size - 1)].id
    }

    /** Back through the tabs: the one before the current, or false when there is only one. */
    fun goToPreviousTab(): Boolean {
        if (tabs.size <= 1) return false
        val index = tabs.indexOfFirst { it.id == activeId }
        val previous = tabs[(index - 1 + tabs.size) % tabs.size]
        activeId = previous.id
        mode = Mode.Browsing
        return true
    }

    fun closeActiveTab() {
        active?.let { closeTab(it.id) }
    }

    // ---- address ----

    fun openAddress() {
        address = active?.url?.takeIf { Urls.isWeb(it) }?.let { Urls.display(it) } ?: ""
        mode = Mode.Address
    }

    fun closeAddress() {
        mode = Mode.Browsing
        address = ""
    }

    fun updateAddress(text: String) {
        address = text
    }

    fun submitAddress() {
        val target = Urls.normalize(address)
        if (target.isEmpty()) {
            closeAddress()
            return
        }
        val tab = active ?: return
        loadWhenReady(tab, target)
        mode = Mode.Browsing
        address = ""
    }

    fun openInActive(url: String) {
        val tab = active ?: return
        loadWhenReady(tab, url)
        mode = Mode.Browsing
    }

    /**
     * Loads only once the blocklist is in memory, so the first page of a session is blocked
     * too. Capped: a broken list must never stop him browsing.
     */
    private fun loadWhenReady(tab: BrowserTab, url: String) {
        if (Blocklist.ready) {
            tab.load(url)
            return
        }
        viewModelScope.launch {
            var waited = 0
            while (!Blocklist.ready && waited < 3000) {
                kotlinx.coroutines.delay(50)
                waited += 50
            }
            tab.load(url)
        }
    }

    // ---- tab grid ----

    fun openTabs() {
        active?.capture()
        mode = Mode.Tabs
    }

    fun closeTabs() {
        mode = Mode.Browsing
    }

    // ---- history for suggestions and frequent sites ----

    fun rememberVisit(title: String, url: String) {
        if (!Urls.isWeb(url)) return
        val host = Urls.host(url)
        if (host.isEmpty()) return
        val entry = Recent(title.ifBlank { host }, url)
        val existing = recents.indexOfFirst { Urls.host(it.url) == host }
        if (existing >= 0) recents[existing] = entry else recents.add(0, entry)
        while (recents.size > 30) recents.removeAt(recents.size - 1)
    }

    /** Frequent sites: what he actually opened, then the built-in five. */
    fun frequent(limit: Int = 5): List<Pair<String, String>> {
        val seen = HashSet<String>()
        val out = ArrayList<Pair<String, String>>(limit)
        for (recent in recents) {
            val host = Urls.host(recent.url)
            if (host.isEmpty() || !seen.add(host)) continue
            out.add(host to recent.url)
            if (out.size == limit) return out
        }
        val app = getApplication<Application>()
        val names = app.resources.getStringArray(R.array.default_site_names)
        val urls = app.resources.getStringArray(R.array.default_site_urls)
        for (i in names.indices) {
            if (out.size == limit) break
            val host = Urls.host(urls[i])
            if (!seen.add(host)) continue
            out.add(names[i] to urls[i])
        }
        return out
    }

    // ---- intents ----

    fun openFromIntent(url: String) {
        if (url.isBlank()) return
        newTab(url)
    }

    private fun openExternal(url: String) {
        val app = getApplication<Application>()
        runCatching {
            app.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    override fun onCleared() {
        tabs.forEach { it.destroy() }
        tabs.clear()
        super.onCleared()
    }
}
