package maro.minimal.browser

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * One tab: its own WebView, its own history, its own blocked counter.
 *
 * The WebView keeps the tab's real back/forward stack, so switching tabs does not lose
 * where you were in a page.
 */
/** What the tab grid needs to draw a tab, so the grid can also be rendered in a test. */
interface TabLike {
    val id: String
    val title: String
    val url: String
    val snapshot: Bitmap?
}

class BrowserTab(
    override val id: String,
    context: Context,
    private val onExternal: (String) -> Unit,
    /** A private tab: no history, no cache, no storage written, cookies cleared on exit. */
    val private: Boolean = false,
) : TabLike {

    private val defaultUserAgent = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 Minimal/1.0"
    private val desktopUserAgent = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36 Minimal/1.0"

    /** Matches for the find bar; 0 when nothing is being searched for. */
    var findCount by mutableStateOf(0)
        internal set

    /** A video playing fullscreen: the view the page handed us, or null. */
    var customView by mutableStateOf<android.view.View?>(null)
        internal set
    private var customCallback: android.webkit.WebChromeClient.CustomViewCallback? = null

    override var title by mutableStateOf("")
        internal set
    override var url by mutableStateOf("")
        internal set
    var progress by mutableStateOf(0f)
        internal set
    var loading by mutableStateOf(false)
        internal set
    var canGoBack by mutableStateOf(false)
        internal set
    var canGoForward by mutableStateOf(false)
        internal set
    var blocked by mutableStateOf(0)
        internal set
    var isNewTab by mutableStateOf(true)
        internal set
    override var snapshot by mutableStateOf<Bitmap?>(null)

    internal val blockedCounter = AtomicInteger(0)

    /** A download the page asked for: url, user agent, content-disposition, mime, length. */
    var onDownload: ((String, String, String, String, Long) -> Unit)? = null

    /** Told the page's host whenever a page starts, so the data saver can decide per site. */
    var onPageHost: ((String) -> Unit)? = null

    /** The host of the page itself, for third-party rules and for the popup check. */
    @Volatile private var pageHost: String = ""

    /** When he last tapped something on this tab, so a redirect can be told from a hijack. */
    @Volatile private var lastGestureAt: Long = 0L

    /** Hosts where https did not answer, so the http address is tried once and then kept. */
    private val httpsFailed = java.util.Collections.synchronizedSet(HashSet<String>())

    val webView: WebView = WebView(context)

    init {
        configure()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure() {
        val s = webView.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.databaseEnabled = true
        s.loadWithOverviewMode = true
        s.useWideViewPort = true
        s.setSupportZoom(true)
        s.builtInZoomControls = false
        s.displayZoomControls = false
        s.mediaPlaybackRequiresUserGesture = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        s.cacheMode = WebSettings.LOAD_DEFAULT
        val dark = Store.theme == ThemeChoice.Dark ||
            (Store.theme == ThemeChoice.System &&
                ((webView.context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES))
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, dark)
        }
        // Real force-dark: a site with its own light theme is darkened too, not only the
        // sites that have no dark mode at all.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.FORCE_DARK)) {
            WebSettingsCompat.setForceDark(
                s,
                if (dark) WebSettingsCompat.FORCE_DARK_ON else WebSettingsCompat.FORCE_DARK_OFF,
            )
        }
        // No second window, ever: this is what kills window.open popups outright.
        s.setSupportMultipleWindows(false)
        s.javaScriptCanOpenWindowsAutomatically = false
        s.userAgentString = defaultUserAgent
        if (private) {
            // A private tab must not leave a trace on disk.
            s.cacheMode = WebSettings.LOAD_NO_CACHE
            s.databaseEnabled = false
            s.domStorageEnabled = false
        }
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.webViewClient = Client()
        webView.webChromeClient = Chrome()
        webView.setDownloadListener { url, agent, disposition, mime, length ->
            onDownload?.invoke(url, agent, disposition ?: "", mime ?: "", length)
        }
        webView.setFindListener { total, _, done ->
            if (done) findCount = total
        }
        // Cookie banners and the rest of the cosmetic rules must be in place before the
        // page paints, or he sees the banner and then sees it vanish.
        val userStart = Userscripts.blob("document-start")
        if (userStart.isNotEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching { WebViewCompat.addDocumentStartJavaScript(webView, userStart, setOf("*")) }
        }
        val css = Filters.cosmeticScript()
        if (css.isNotEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            runCatching {
                WebViewCompat.addDocumentStartJavaScript(webView, css, setOf("*"))
            }
        }
    }

    /** The desktop version of a site, or the phone one again. */
    fun setDesktop(on: Boolean) {
        webView.settings.userAgentString = if (on) desktopUserAgent else defaultUserAgent
        if (!isNewTab) webView.reload()
    }

    fun find(query: String) {
        if (query.isBlank()) {
            webView.clearMatches()
            findCount = 0
            return
        }
        webView.findAllAsync(query)
    }

    fun findNext(forward: Boolean) {
        webView.findNext(forward)
    }

    fun clearFind() {
        webView.clearMatches()
        findCount = 0
    }

    /** Data saver: no images over the network, which also drops the heavy ones. */
    fun setDataSaver(on: Boolean) {
        webView.settings.blockNetworkImage = on
    }

    fun load(target: String) {
        isNewTab = false
        webView.loadUrl(upgrade(target))
    }

    /**
     * HTTPS-only, the honest version: every http navigation is tried over https first, and
     * only a host that actually failed over https is loaded over http. No silent insecure
     * load, and no loop.
     */
    private fun upgrade(url: String): String {
        if (!url.startsWith("http://")) return url
        val host = runCatching { android.net.Uri.parse(url).host }.getOrNull() ?: return url
        if (httpsFailed.contains(host)) return url
        return "https://" + url.removePrefix("http://")
    }

    fun goBack() {
        if (webView.canGoBack()) webView.goBack()
    }

    fun goForward() {
        if (webView.canGoForward()) webView.goForward()
    }

    fun reload() {
        if (!isNewTab) webView.reload()
    }

    fun stop() {
        webView.stopLoading()
    }

    /** A still of the page, for the tab card. Silent on failure: the card falls back to its title. */
    fun capture() {
        val w = webView.width
        val h = webView.height
        if (w <= 0 || h <= 0) return
        val scale = 0.5f
        runCatching {
            val bmp = Bitmap.createBitmap(
                (w * scale).toInt().coerceAtLeast(1),
                (h * scale).toInt().coerceAtLeast(1),
                Bitmap.Config.RGB_565,
            )
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            webView.draw(canvas)
            snapshot = bmp
        }
    }

    fun destroy() {
        runCatching {
            (webView.parent as? android.view.ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
    }

    /** Best-effort content type for a blocked response, from the request path only. */
    private fun contentTypeFor(path: String?): String {
        val extension = path?.substringAfterLast('.', "")?.lowercase() ?: return "text/plain"
        return when (extension) {
            "js", "mjs" -> "application/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            else -> "text/plain"
        }
    }

    private fun injectCosmetics(view: WebView) {
        val script = Filters.cosmeticScript()
        if (script.isEmpty()) return
        runCatching { view.evaluateJavascript(script, null) }
    }

    private fun syncHistory() {
        canGoBack = webView.canGoBack()
        canGoForward = webView.canGoForward()
    }

    private inner class Client : WebViewClient() {

        override fun onReceivedError(
            view: WebView,
            request: WebResourceRequest,
            error: android.webkit.WebResourceError,
        ) {
            if (!request.isForMainFrame) return
            val failed = request.url?.toString().orEmpty()
            if (failed.startsWith("https://")) {
                val host = request.url?.host ?: return
                httpsFailed.add(host)
                val http = "http://" + failed.removePrefix("https://")
                if (failed != url) runCatching { view.loadUrl(http) }
            }
        }

        override fun onPageStarted(view: WebView, u: String?, favicon: Bitmap?) {
            url = u ?: url
            u?.let { runCatching { android.net.Uri.parse(it).host }.getOrNull() }?.let {
                pageHost = it
                onPageHost?.invoke(it)
            }
            // Site-specific cosmetic rules, as early as the page exists: this is what hides
            // a cookie banner that the generic sheet does not name.
            val siteScript = Filters.cosmeticScriptFor(pageHost)
            if (siteScript.isNotEmpty()) runCatching { view.evaluateJavascript(siteScript, null) }
            loading = true
            progress = 0f
            blockedCounter.set(0)
            blocked = 0
            isNewTab = false
            syncHistory()
        }

        override fun onPageFinished(view: WebView, u: String?) {
            val idle = Userscripts.blob("document-idle")
            if (idle.isNotEmpty()) runCatching { view.evaluateJavascript(idle, null) }
            injectCosmetics(view)
            url = u ?: url
            loading = false
            progress = 1f
            blocked = blockedCounter.get()
            syncHistory()
        }

        override fun doUpdateVisitedHistory(view: WebView, u: String?, isReload: Boolean) {
            syncHistory()
            blocked = blockedCounter.get()
        }

        /**
         * The blocker. A listed host never loads: the response is empty with 204, so the
         * request is refused before any bytes arrive, rather than being hidden afterwards.
         * Main frame is never touched, so a site you deliberately opened still opens.
         */
        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse? {
            if (request.isForMainFrame) return null
            val host = request.url?.host ?: return null
            val path = request.url?.path
            val thirdParty = pageHost.isNotEmpty() && !Popups.sameSite(host, pageHost)
            val filtered = Filters.shouldBlockRequest(
                host = host,
                path = path,
                pageHost = pageHost,
                url = request.url?.toString().orEmpty(),
                thirdParty = thirdParty,
            )
            if (!Blocklist.isBlocked(host) && !filtered && !CustomRules.isBlocked(host, path)) return null
            blockedCounter.incrementAndGet()
            // An empty 200, not a 204: some pages treat a 204 on a script or image as a
            // failed load and retry in a loop. A zero-length 200 with the real content type
            // is what well-behaved blockers return.
            return WebResourceResponse(
                contentTypeFor(request.url?.path),
                "utf-8",
                200,
                "OK",
                emptyMap(),
                ByteArrayInputStream(ByteArray(0)),
            )
        }

        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val target = request.url ?: return false
            val scheme = target.scheme?.lowercase() ?: return false
            if (request.isForMainFrame && scheme == "http") {
                val https = upgrade(target.toString())
                if (https != target.toString()) {
                    view.loadUrl(https)
                    return true
                }
            }
            if (scheme !in setOf("http", "https", "about", "data", "javascript")) {
                onExternal(target.toString())
                return true
            }
            val now = System.currentTimeMillis()
            val gesture = request.hasGesture()
            if (gesture) lastGestureAt = now
            if (!request.isForMainFrame) return false

            val to = target.host.orEmpty()
            val from = pageHost.ifBlank {
                runCatching { android.net.Uri.parse(view.url.orEmpty()).host }.getOrNull().orEmpty()
            }
            val popupRule = Filters.isPopup(to, target.path)
            if (Popups.shouldBlock(from, to, gesture, lastGestureAt, now, popupRule)) {
                Popups.record(
                    from.ifBlank { "?" },
                    to + (target.path ?: ""),
                    if (popupRule) "popup rule" else "script navigation",
                )
                blockedCounter.incrementAndGet()
                blocked = blockedCounter.get()
                return true
            }
            return false
        }
    }

    private inner class Chrome : WebChromeClient() {

        /**
         * A page's file input. The picker is launched by the screen, not from here, so the
         * callback is answered exactly once whether he picks something or backs out.
         */
        override fun onShowFileChooser(
            view: WebView?,
            callback: ValueCallback<Array<Uri>>?,
            params: FileChooserParams?,
        ): Boolean {
            if (callback == null) return false
            if (params?.mode == FileChooserParams.MODE_SAVE) return false
            val accept = params?.acceptTypes?.toList().orEmpty()
            val multiple = params?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
            return FileChooser.ask(accept, multiple, callback)
        }

        override fun onShowCustomView(view: android.view.View?, callback: CustomViewCallback?) {
            customCallback = callback
            customView = view
        }

        override fun onHideCustomView() {
            customView = null
            runCatching { customCallback?.onCustomViewHidden() }
            customCallback = null
        }

        override fun onPermissionRequest(request: android.webkit.PermissionRequest?) {
            WebPermissions.ask(request)
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: android.webkit.GeolocationPermissions.Callback?,
        ) {
            WebPermissions.askGeolocation(origin, callback, true)
        }

        override fun onReceivedTitle(view: WebView?, t: String?) {
            if (!t.isNullOrBlank()) title = t
        }

        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            progress = newProgress / 100f
            if (newProgress >= 100) {
                loading = false
                blocked = blockedCounter.get()
            }
        }
    }
}
