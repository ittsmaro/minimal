package maro.minimal.browser

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch
import maro.minimal.R
import maro.minimal.downloads.DownloadService
import maro.minimal.downloads.Downloads

/**
 * Holds the tabs and the three UI states. One source of truth for what back does, so the
 * activity never double-pops and never exits from a nested screen.
 */
class BrowserViewModel(app: Application) : AndroidViewModel(app) {

    enum class Mode { Browsing, Address, Tabs, Downloads, History, Bookmarks, Settings, Reader, Extensions }

    /** A download the page asked for, waiting for him to say yes. */
    data class PendingDownload(
        val url: String,
        val agent: String,
        val disposition: String,
        val mime: String,
        val length: Long,
        val name: String,
    )

    data class Recent(val title: String, val url: String)

    val tabs = mutableStateListOf<BrowserTab>()

    var activeId by mutableStateOf("")
        private set

    var mode by mutableStateOf(Mode.Browsing)
        private set

    var address by mutableStateOf("")
        private set

    val recents = mutableStateListOf<Recent>()

    var pendingDownload by mutableStateOf<PendingDownload?>(null)
        private set

    /** The find bar, when it is open. */
    var finding by mutableStateOf(false)
        private set
    var desktop by mutableStateOf(false)
        private set

    var readerTitle by mutableStateOf("")
        private set
    var readerText by mutableStateOf("")
        private set
    var findQuery by mutableStateOf("")
        private set

    private var seq = 0

    init {
        Store.init(getApplication())
        Userscripts.init(getApplication())
        CustomRules.init(getApplication())
        Downloads.init(getApplication())
        // A folder grant can be revoked between launches; drop it rather than failing every
        // download with a security exception.
        if (Downloads.folder != null && !Downloads.hasFolderAccess(getApplication())) {
            Downloads.forgetFolder(getApplication())
        }
        Downloads.onFinished = { item ->
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(
                    getApplication(),
                    getApplication<Application>().getString(R.string.download_done, item.name),
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
        }
        viewModelScope.launch {
            Blocklist.load(getApplication())
            Filters.load(getApplication())
        }
        newTab()
    }

    val active: BrowserTab?
        get() = tabs.firstOrNull { it.id == activeId }

    // ---- tabs ----

    fun newTab(url: String? = null, private: Boolean = false) {
        val tab = BrowserTab("tab-${++seq}", getApplication(), ::openExternal, private)
        tab.onDownload = ::beginDownload
        tab.onPageHost = { host -> applyDataSaver(tab, host) }
        tabs.add(tab)
        activeId = tab.id
        mode = Mode.Browsing
        val start = url ?: Store.homepage.takeIf { it.isNotBlank() }
        if (!start.isNullOrBlank()) loadWhenReady(tab, start)
    }

    fun selectTab(id: String) {
        activeId = id
        mode = Mode.Browsing
    }

    fun closeTab(id: String) {
        val index = tabs.indexOfFirst { it.id == id }
        if (index < 0) return
        val tab = tabs.removeAt(index)
        val wasPrivate = tab.private
        tab.destroy()
        if (wasPrivate && tabs.none { it.private }) sweepPrivateData()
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

    // ---- library and settings ----

    fun openHistory() { mode = Mode.History }

    fun openBookmarks() { mode = Mode.Bookmarks }

    fun openSettings() { mode = Mode.Settings }

    fun openExtensions() { mode = Mode.Extensions }

    fun closeLibrary() { mode = Mode.Browsing }

    fun clearHistory() = Store.clearHistory(getApplication())

    fun removeHistory(url: String) = Store.removeHistory(getApplication(), url)

    fun clearBookmarks() = Store.clearBookmarks(getApplication())

    fun removeBookmark(url: String) = Store.removeBookmark(getApplication(), url)

    fun toggleBookmark() {
        val tab = active ?: return
        if (!Urls.isWeb(tab.url)) return
        Store.toggleBookmark(getApplication(), tab.url, tab.title)
    }

    fun isBookmarked(): Boolean = Store.isBookmarked(active?.url ?: "")

    fun shareActive() {
        val tab = active ?: return
        if (!Urls.isWeb(tab.url)) return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, tab.url)
            putExtra(Intent.EXTRA_SUBJECT, tab.title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            getApplication<Application>().startActivity(
                Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun toggleDesktop() {
        desktop = !desktop
        active?.setDesktop(desktop)
    }

    /** Pull the article out of the page and show it in our own type. */
    fun openReader() {
        val tab = active ?: return
        tab.webView.evaluateJavascript(Reader.EXTRACT) { raw ->
            val (title, text) = Reader.parse(raw)
            readerTitle = title.ifBlank { tab.title }
            readerText = text
            mode = Mode.Reader
        }
    }

    fun closeReader() {
        mode = Mode.Browsing
        readerText = ""
        readerTitle = ""
    }

    fun openFind() {
        finding = true
    }

    fun closeFind() {
        finding = false
        findQuery = ""
        active?.clearFind()
    }

    fun updateFind(query: String) {
        findQuery = query
        active?.find(query)
    }

    fun findNext(forward: Boolean) {
        active?.findNext(forward)
    }

    /**
     * Data saver: images off over the network on mobile data, unless he has excused this
     * site. On Wi-Fi nothing is blocked.
     */
    fun applyDataSaver(tab: BrowserTab, host: String) {
        val saver = Store.dataSaver && isCellular() && !Store.dataSaverAllows(host)
        tab.setDataSaver(saver)
    }

    private fun isCellular(): Boolean {
        val manager = getApplication<Application>().getSystemService(android.net.ConnectivityManager::class.java)
            ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    fun toggleDataSaverForActiveSite() {
        val host = Urls.host(active?.url ?: "")
        if (host.isBlank()) return
        Store.toggleDataSaverException(getApplication(), host)
        active?.let { applyDataSaver(it, host) }
    }

    fun setDataSaver(on: Boolean) {
        Store.setDataSaver(getApplication(), on)
        tabs.forEach { applyDataSaver(it, Urls.host(it.url)) }
    }

    fun setSearchEngine(engine: SearchEngine) = Store.setSearchEngine(getApplication(), engine)

    fun setHomepage(value: String) = Store.setHomepage(getApplication(), value)

    fun setTheme(value: ThemeChoice) = Store.setTheme(getApplication(), value)

    /**
     * Private browsing on Android's WebView shares one data directory, so a private tab is
     * made private by writing nothing and by wiping cookies and storage when the last
     * private tab closes, rather than by pretending the directory is separate.
     */
    private fun sweepPrivateData() {
        runCatching { android.webkit.CookieManager.getInstance().removeAllCookies(null) }
        runCatching { android.webkit.CookieManager.getInstance().flush() }
        runCatching { android.webkit.WebStorage.getInstance().deleteAllData() }
        runCatching { android.webkit.WebViewDatabase.getInstance(getApplication()).clearFormData() }
        runCatching { android.webkit.WebViewDatabase.getInstance(getApplication()).clearHttpAuthUsernamePassword() }
        tabs.forEach { runCatching { it.webView.clearCache(true) } }
    }

    // ---- downloads ----

    val downloads: List<Downloads.Item>
        get() = Downloads.items

    fun openDownloads() {
        mode = Mode.Downloads
    }

    fun closeDownloads() {
        mode = Mode.Browsing
    }

    fun downloadFolderLabel(): String? = Downloads.folderLabel(getApplication())

    fun chooseFolder(uri: Uri?) {
        if (uri == null) return
        Downloads.setFolder(getApplication(), uri)
    }

    /**
     * A page asked to download something. The cookie goes with it: a file behind a login is
     * the common case, and a request without the session downloads a login page instead.
     */
    private fun beginDownload(
        url: String,
        agent: String,
        disposition: String,
        mime: String,
        length: Long,
    ) {
        if (!Urls.isWeb(url)) return
        val app = getApplication<Application>()
        pendingDownload = PendingDownload(
            url = url,
            agent = agent.ifBlank { app.packageName },
            disposition = disposition,
            mime = mime,
            length = length,
            name = Downloads.nameFor(url, disposition, Downloads.normalizeMime(mime, disposition, url)),
        )
    }

    /** He said yes: start it and show him the list. */
    fun confirmDownload() {
        val pending = pendingDownload ?: return
        pendingDownload = null
        val app = getApplication<Application>()
        val cookie = runCatching { CookieManager.getInstance().getCookie(pending.url) }.getOrNull() ?: ""
        Downloads.enqueue(
            context = app,
            url = pending.url,
            name = pending.name,
            mime = pending.mime,
            disposition = pending.disposition,
            length = pending.length,
            cookie = cookie,
            ua = pending.agent,
        )
        DownloadService.start(app)
        mode = Mode.Downloads
    }

    fun cancelDownload() {
        pendingDownload = null
    }

    fun pauseDownload(id: String) = Downloads.pause(id)

    fun resumeDownload(id: String) = Downloads.resume(id)

    fun retryDownload(id: String) = Downloads.retry(getApplication(), id)

    fun removeDownload(id: String, deleteFile: Boolean = true) =
        Downloads.remove(getApplication(), id, deleteFile)

    fun copyDownloadLink(item: Downloads.Item) {
        val app = getApplication<Application>()
        val clipboard = app.getSystemService(android.content.ClipboardManager::class.java)
        clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("link", item.url))
        android.widget.Toast.makeText(app, R.string.copied, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun openDownload(item: Downloads.Item) = Downloads.open(getApplication(), item)

    // ---- history for suggestions and frequent sites ----

    fun rememberVisit(title: String, url: String) {
        if (!Urls.isWeb(url)) return
        if (active?.private == true) return
        val host = Urls.host(url)
        if (host.isEmpty()) return
        Store.addHistory(getApplication(), url, title)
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
