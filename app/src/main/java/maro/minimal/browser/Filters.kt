package maro.minimal.browser

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.zip.GZIPInputStream

/**
 * EasyList-style filtering on top of the domain list.
 *
 * The domain list (block.domains) is the fast first pass: a hashed set, one binary search.
 * This adds the two things a hosts list cannot do:
 *
 *  - path rules, from `||host/path` entries: only checked when the request host matches a
 *    rule's host, so the cost is a map lookup plus a handful of substring tests, not a scan
 *    of every rule on every request;
 *  - cosmetic rules, a stylesheet of generic selectors injected into the page, which hides
 *    first-party ad containers that cannot be blocked without breaking the site.
 *
 * Deliberately not implemented yet, and reported as such: `$` option qualifiers (a rule with
 * options is applied as if it had none, which is the conservative direction only for
 * third-party rules), `@@` exception rules, wildcard patterns and regex rules. Those are the
 * next slice of work, not something this build pretends to have.
 */
object Filters {

    private const val TAG = "Filters"
    private const val PATHS = "block.paths"
    private const val PATHS3 = "block.paths3"
    private const val POPUP = "block.popup"
    private const val COSMETIC = "block.cosmetic"

    @Volatile private var hostPaths: Map<String, Array<String>> = emptyMap()

    /** `$third-party` path rules: only checked when the request is not from the page's own site. */
    @Volatile private var hostPathsThird: Map<String, Array<String>> = emptyMap()

    /** `$popup` rules: the URLs that must never open as a navigation. */
    @Volatile private var popupHosts: Map<String, Array<String>> = emptyMap()

    @Volatile var thirdPartyRuleCount: Int = 0
        private set

    @Volatile var popupRuleCount: Int = 0
        private set

    @Volatile var pathRuleCount: Int = 0
        private set

    @Volatile var selectorCount: Int = 0
        private set

    @Volatile var ready: Boolean = false
        private set

    @Volatile var lastError: String = ""
        private set

    @Volatile private var cosmeticJs: String = ""

    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        if (ready) return@withContext
        try {
            val map = HashMap<String, MutableList<String>>(8192)
            context.assets.open(PATHS).use { GZIPInputStream(it) }.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(line.substring(tab + 1))
                }
            }
            hostPaths = map.mapValues { it.value.toTypedArray() }
            pathRuleCount = hostPaths.values.sumOf { it.size }

            hostPathsThird = read(context, PATHS3)
            thirdPartyRuleCount = hostPathsThird.values.sumOf { it.size }
            popupHosts = read(context, POPUP)
            popupRuleCount = popupHosts.values.sumOf { it.size }

            val css = context.assets.open(COSMETIC).use { GZIPInputStream(it) }
                .bufferedReader().readText()
            selectorCount = css.count { it == ',' } + css.count { it == '{' }
            cosmeticJs = buildJs(css)
            ready = true
            Log.i(TAG, "filters: $pathRuleCount path rules, $selectorCount selectors")
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "filters failed to load", t)
        }
    }

    private fun readStream(stream: java.io.InputStream?): Map<String, Array<String>> {
        if (stream == null) return emptyMap()
        val map = HashMap<String, MutableList<String>>(256)
        stream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab < 0) continue
                map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(line.substring(tab + 1))
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    private fun read(context: Context, asset: String): Map<String, Array<String>> {
        val map = HashMap<String, MutableList<String>>(256)
        runCatching {
            context.assets.open(asset).use { GZIPInputStream(it) }.bufferedReader().useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab < 0) continue
                    map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(line.substring(tab + 1))
                }
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    /** Test seam: load from streams instead of assets. */
    fun loadFrom(
        paths: java.io.InputStream,
        cosmetic: java.io.InputStream,
        popup: java.io.InputStream? = null,
        thirdParty: java.io.InputStream? = null,
    ) {
        val map = HashMap<String, MutableList<String>>()
        paths.bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(line.substring(tab + 1))
            }
        }
        hostPaths = map.mapValues { it.value.toTypedArray() }
        pathRuleCount = hostPaths.values.sumOf { it.size }

        popupHosts = readStream(popup)
        popupRuleCount = popupHosts.values.sumOf { it.size }
        hostPathsThird = readStream(thirdParty)
        thirdPartyRuleCount = hostPathsThird.values.sumOf { it.size }
        val css = cosmetic.bufferedReader().readText()
        selectorCount = css.count { it == ',' } + css.count { it == '{' }
        cosmeticJs = buildJs(css)
        ready = true
    }

    /** Host-anchored path rules: `||example.com/ads/` blocks that path on that host. */
    fun shouldBlockPath(host: String, path: String?, thirdParty: Boolean = false): Boolean {
        if (matches(hostPaths, host, path)) return true
        return thirdParty && matches(hostPathsThird, host, path, allowEmptyPath = true)
    }

    /** `$popup`: this host and path must never become a navigation. */
    fun isPopup(host: String?, path: String?): Boolean {
        val h = host ?: return false
        return matches(popupHosts, h, path, allowEmptyPath = true)
    }

    /**
     * Walks the host and its parent domains, because `||example.com` covers
     * ads.example.com too. An empty path rule means the whole host.
     */
    private fun matches(
        map: Map<String, Array<String>>,
        host: String,
        path: String?,
        allowEmptyPath: Boolean = false,
    ): Boolean {
        if (map.isEmpty()) return false
        val h = host.lowercase()
        if (h.isEmpty()) return false
        var from = 0
        while (true) {
            val rules = map[h.substring(from)]
            if (rules != null) {
                for (rule in rules) {
                    if (rule.isEmpty()) {
                        if (allowEmptyPath) return true
                    } else if (path != null && path.contains(rule)) {
                        return true
                    }
                }
            }
            val dot = h.indexOf('.', from)
            if (dot < 0) return false
            from = dot + 1
            if (h.indexOf('.', from) < 0) return false
        }
    }

    /** The stylesheet, as a self-contained script, or empty when there is nothing to inject. */
    fun cosmeticScript(): String = cosmeticJs

    private fun buildJs(css: String): String {
        if (css.isEmpty()) return ""
        val quoted = buildString {
            append('"')
            for (c in css) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> {}
                    else -> append(c)
                }
            }
            append('"')
        }
        return "(function(){try{if(document.getElementById('__minimal_css'))return;" +
            "var s=document.createElement('style');s.id='__minimal_css';s.textContent=$quoted;" +
            "(document.head||document.documentElement).appendChild(s);}catch(e){}})()"
    }

    fun diagnosticsText(): String = buildString {
        appendLine("EasyList filters")
        appendLine("path rules: $pathRuleCount")
        appendLine("third-party path rules: $thirdPartyRuleCount")
        appendLine("popup rules: $popupRuleCount")
        appendLine("cosmetic selectors: $selectorCount")
        appendLine("loaded: $ready")
        appendLine("error: ${lastError.ifEmpty { "none" }}")
    }
}
