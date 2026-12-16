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
    private const val COSMETIC = "block.cosmetic"

    @Volatile private var hostPaths: Map<String, Array<String>> = emptyMap()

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

    /** Test seam: load from streams instead of assets. */
    fun loadFrom(paths: java.io.InputStream, cosmetic: java.io.InputStream) {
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
        val css = cosmetic.bufferedReader().readText()
        selectorCount = css.count { it == ',' } + css.count { it == '{' }
        cosmeticJs = buildJs(css)
        ready = true
    }

    /** Host-anchored path rules: `||example.com/ads/` blocks that path on that host. */
    fun shouldBlockPath(host: String, path: String?): Boolean {
        val map = hostPaths
        if (map.isEmpty() || path.isNullOrEmpty()) return false
        val h = host.lowercase()
        var from = 0
        while (true) {
            val rules = map[h.substring(from)]
            if (rules != null) {
                for (rule in rules) if (path.contains(rule)) return true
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
        appendLine("cosmetic selectors: $selectorCount")
        appendLine("loaded: $ready")
        appendLine("error: ${lastError.ifEmpty { "none" }}")
    }
}
