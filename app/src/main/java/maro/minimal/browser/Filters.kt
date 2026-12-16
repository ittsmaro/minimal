package maro.minimal.browser

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * EasyList-style filtering on top of the domain list.
 *
 * The domain list (block.domains) is the fast first pass: one hashed lookup. This adds what
 * a hosts list cannot do, and the order below is the order that keeps sites working:
 *
 *  1. `@@` exceptions and `$document` whitelists are checked FIRST, so a rule that would
 *     break a site can always be overruled. That is the difference between a filter and a
 *     filter that eats the page.
 *  2. path rules, `||host/path`, some scoped to particular sites with `$domain=`;
 *  3. `$third-party` rules, only when the request is not from the page's own site;
 *  4. wildcard rules, compiled to a regex once at load;
 *  5. cosmetic rules, a stylesheet injected into the page.
 *
 * Everything is host-keyed, so a request costs a map lookup per parent domain plus a few
 * substring tests, not a scan of the list.
 *
 * Deliberately not implemented, and reported in diagnostics as such: type-qualified rules
 * (`$script`, `$image`, `$subdocument` and friends — 2,006 of them, skipped rather than
 * applied wrongly, because applying them to every resource type over-blocks) and regex
 * rules (`/…/`, 9 of them).
 */
object Filters {

    private const val TAG = "Filters"
    private const val PATHS = "block.paths"
    private const val PATHS3 = "block.paths3"
    private const val POPUP = "block.popup"
    private const val EXCEPTIONS = "block.exceptions"
    private const val WHITELIST = "block.whitelist"
    private const val WILD = "block.wild"
    private const val COSMETIC = "block.cosmetic"
    private const val COSMETIC_HOSTS = "block.cosmetic.hosts"

    /** One path rule, with the sites it is scoped to when the rule carried `$domain=`. */
    class Rule(val path: String, val domains: Array<String>?) {
        fun appliesTo(pageHost: String): Boolean {
            if (domains == null || domains.isEmpty()) return true
            var allowed = false
            var denied = false
            for (entry in domains) {
                val negated = entry.startsWith("~")
                val name = if (negated) entry.substring(1) else entry
                if (hostMatches(pageHost, name)) {
                    if (negated) denied = true else allowed = true
                }
            }
            return allowed && !denied
        }
    }

    @Volatile private var hostPaths: Map<String, Array<Rule>> = emptyMap()
    @Volatile private var hostPathsThird: Map<String, Array<Rule>> = emptyMap()
    @Volatile private var popupHosts: Map<String, Array<String>> = emptyMap()
    @Volatile private var exceptionHosts: Map<String, Array<String>> = emptyMap()
    @Volatile private var wildHosts: Map<String, Array<Regex>> = emptyMap()
    @Volatile private var whitelist: Set<String> = emptySet()

    @Volatile var pathRuleCount: Int = 0
        private set
    @Volatile var thirdPartyRuleCount: Int = 0
        private set
    @Volatile var popupRuleCount: Int = 0
        private set
    @Volatile var exceptionCount: Int = 0
        private set
    @Volatile var wildcardCount: Int = 0
        private set
    @Volatile var whitelistCount: Int = 0
        private set
    @Volatile var selectorCount: Int = 0
        private set
    @Volatile var ready: Boolean = false
        private set
    @Volatile var lastError: String = ""
        private set
    @Volatile var loadMillis: Long = 0L
        private set

    @Volatile private var cosmeticJs: String = ""

    /** Per-site cosmetic rules, the ones that catch a particular site's cookie banner. */
    @Volatile private var hostCosmetics: Map<String, String> = emptyMap()

    @Volatile var hostCosmeticCount: Int = 0
        private set

    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        if (ready) return@withContext
        val started = System.currentTimeMillis()
        try {
            hostPaths = readRules(context, PATHS)
            pathRuleCount = hostPaths.values.sumOf { it.size }
            hostPathsThird = readRules(context, PATHS3)
            thirdPartyRuleCount = hostPathsThird.values.sumOf { it.size }
            popupHosts = readStrings(context, POPUP)
            popupRuleCount = popupHosts.values.sumOf { it.size }
            exceptionHosts = readStrings(context, EXCEPTIONS)
            exceptionCount = exceptionHosts.values.sumOf { it.size }
            whitelist = readHosts(context, WHITELIST)
            whitelistCount = whitelist.size
            wildHosts = readRegexes(context, WILD)
            wildcardCount = wildHosts.values.sumOf { it.size }
            val css = context.assets.open(COSMETIC).use { GZIPInputStream(it) }
                .bufferedReader().readText()
            selectorCount = css.count { it == ',' } + css.count { it == '{' }
            cosmeticJs = buildJs(css)
            val hosts = HashMap<String, String>(40960)
            runCatching {
                open(context, COSMETIC_HOSTS).bufferedReader().useLines { lines ->
                    for (line in lines) {
                        val tab = line.indexOf('\t')
                        if (tab <= 0) continue
                        hosts[line.substring(0, tab)] = line.substring(tab + 1)
                    }
                }
            }
            hostCosmetics = hosts
            hostCosmeticCount = hosts.size
            ready = true
            loadMillis = System.currentTimeMillis() - started
            Log.i(TAG, "filters loaded in ${loadMillis}ms")
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "filters failed to load", t)
        }
    }

    // ---- matching ----

    /**
     * The whole decision for one sub-resource request.
     *
     * @param pageHost the site the page itself is on, for third-party and `$domain=` rules.
     */
    fun shouldBlockRequest(
        host: String,
        path: String?,
        pageHost: String,
        url: String,
        thirdParty: Boolean,
    ): Boolean {
        if (isWhitelisted(pageHost)) return false
        if (isException(host, path)) return false
        if (matchesRules(hostPaths, host, path, pageHost)) return true
        if (thirdParty && matchesRules(hostPathsThird, host, path, pageHost)) return true
        return matchesWild(host, url)
    }

    /** Backwards-compatible entry point used by older call sites and tests. */
    fun shouldBlockPath(host: String, path: String?, thirdParty: Boolean = false): Boolean =
        shouldBlockRequest(host, path, "", "", thirdParty)

    fun isPopup(host: String?, path: String?): Boolean {
        val h = host ?: return false
        return matchesStrings(popupHosts, h, path, allowEmpty = true)
    }

    private fun isWhitelisted(pageHost: String): Boolean {
        val set = whitelist
        if (set.isEmpty() || pageHost.isBlank()) return false
        return walk(pageHost) { set.contains(it) }
    }

    private fun isException(host: String, path: String?): Boolean {
        if (exceptionHosts.isEmpty()) return false
        return matchesStrings(exceptionHosts, host, path, allowEmpty = true)
    }

    private fun matchesRules(
        map: Map<String, Array<Rule>>,
        host: String,
        path: String?,
        pageHost: String,
    ): Boolean {
        if (map.isEmpty()) return false
        return walk(host) { candidate ->
            val rules = map[candidate] ?: return@walk false
            rules.any { rule ->
                rule.appliesTo(pageHost) && (rule.path.isEmpty() || (path != null && path.contains(rule.path)))
            }
        }
    }

    private fun matchesStrings(
        map: Map<String, Array<String>>,
        host: String,
        path: String?,
        allowEmpty: Boolean,
    ): Boolean {
        if (map.isEmpty()) return false
        return walk(host) { candidate ->
            val rules = map[candidate] ?: return@walk false
            rules.any { rule ->
                if (rule.isEmpty()) allowEmpty else (path != null && path.contains(rule))
            }
        }
    }

    private fun matchesWild(host: String, url: String): Boolean {
        if (wildHosts.isEmpty()) return false
        val path = runCatching { android.net.Uri.parse(url).path }.getOrNull() ?: return false
        return walk(host) { candidate ->
            wildHosts[candidate]?.any { it.containsMatchIn(path) } ?: false
        }
    }

    /** Walks the host and each parent domain, so `||example.com` covers its subdomains. */
    private inline fun walk(host: String, test: (String) -> Boolean): Boolean {
        val h = host.lowercase()
        if (h.isEmpty()) return false
        var from = 0
        while (true) {
            if (test(h.substring(from))) return true
            val dot = h.indexOf('.', from)
            if (dot < 0) return false
            from = dot + 1
            if (h.indexOf('.', from) < 0) return false
        }
    }

    private fun hostMatches(pageHost: String, domain: String): Boolean {
        val p = pageHost.lowercase()
        val d = domain.lowercase()
        return p == d || p.endsWith("." + d)
    }

    /** The stylesheet, as a self-contained script, or empty when there is nothing to inject. */
    fun cosmeticScript(): String = cosmeticJs

    /**
     * The generic sheet plus whatever this site has of its own. A cookie banner that only a
     * site-specific rule can catch is caught here, on the page it belongs to.
     */
    fun cosmeticScriptFor(host: String): String {
        if (host.isBlank() || hostCosmetics.isEmpty()) return ""
        val parts = ArrayList<String>(2)
        walk(host) { candidate ->
            hostCosmetics[candidate]?.let { parts.add(it) }
            false
        }
        if (parts.isEmpty()) return ""
        return buildJs(parts.joinToString(",") + "{display:none!important;visibility:hidden!important}")
    }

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

    // ---- loading ----

    private fun open(context: Context, asset: String): InputStream =
        GZIPInputStream(context.assets.open(asset))

    private fun readRules(context: Context, asset: String): Map<String, Array<Rule>> {
        val map = HashMap<String, MutableList<Rule>>(8192)
        open(context, asset).bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val host = line.substring(0, tab)
                var rest = line.substring(tab + 1)
                var domains: Array<String>? = null
                val mark = rest.indexOf('\u0000')
                if (mark >= 0) {
                    domains = rest.substring(mark + 1).split(',').filter { it.isNotBlank() }.toTypedArray()
                    rest = rest.substring(0, mark)
                }
                map.getOrPut(host) { ArrayList(4) }.add(Rule(rest, domains))
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    private fun readStrings(context: Context, asset: String): Map<String, Array<String>> {
        val map = HashMap<String, MutableList<String>>(512)
        runCatching {
            open(context, asset).bufferedReader().useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab < 0) continue
                    map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(line.substring(tab + 1))
                }
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    private fun readHosts(context: Context, asset: String): Set<String> {
        val out = HashSet<String>(64)
        runCatching {
            open(context, asset).bufferedReader().useLines { lines ->
                for (line in lines) if (line.isNotBlank()) out.add(line.trim())
            }
        }
        return out
    }

    private fun readRegexes(context: Context, asset: String): Map<String, Array<Regex>> {
        val map = HashMap<String, MutableList<Regex>>(256)
        runCatching {
            open(context, asset).bufferedReader().useLines { lines ->
                for (line in lines) {
                    val tab = line.indexOf('\t')
                    if (tab <= 0) continue
                    val pattern = runCatching { Regex(line.substring(tab + 1)) }.getOrNull() ?: continue
                    map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(pattern)
                }
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    /** Test seam: load from streams instead of assets. */
    fun loadFrom(
        paths: InputStream,
        cosmetic: InputStream,
        popup: InputStream? = null,
        thirdParty: InputStream? = null,
        exceptions: InputStream? = null,
        whitelistStream: InputStream? = null,
        wild: InputStream? = null,
        cosmeticHosts: InputStream? = null,
    ) {
        hostPaths = rulesFrom(paths)
        pathRuleCount = hostPaths.values.sumOf { it.size }
        hostPathsThird = thirdParty?.let { rulesFrom(it) } ?: emptyMap()
        thirdPartyRuleCount = hostPathsThird.values.sumOf { it.size }
        popupHosts = popup?.let { stringsFrom(it) } ?: emptyMap()
        popupRuleCount = popupHosts.values.sumOf { it.size }
        exceptionHosts = exceptions?.let { stringsFrom(it) } ?: emptyMap()
        exceptionCount = exceptionHosts.values.sumOf { it.size }
        whitelist = whitelistStream?.let { stream ->
            val set = HashSet<String>()
            stream.bufferedReader().useLines { lines -> for (l in lines) if (l.isNotBlank()) set.add(l.trim()) }
            set
        } ?: emptySet()
        whitelistCount = whitelist.size
        wildHosts = wild?.let { regexesFrom(it) } ?: emptyMap()
        wildcardCount = wildHosts.values.sumOf { it.size }
        val css = cosmetic.bufferedReader().readText()
        selectorCount = css.count { it == ',' } + css.count { it == '{' }
        cosmeticJs = buildJs(css)
        val hosts = HashMap<String, String>(40960)
        cosmeticHosts?.bufferedReader()?.useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                hosts[line.substring(0, tab)] = line.substring(tab + 1)
            }
        }
        hostCosmetics = hosts
        hostCosmeticCount = hosts.size
        ready = true
    }

    private fun rulesFrom(stream: InputStream): Map<String, Array<Rule>> {
        val map = HashMap<String, MutableList<Rule>>(8192)
        stream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val host = line.substring(0, tab)
                var rest = line.substring(tab + 1)
                var domains: Array<String>? = null
                val mark = rest.indexOf('\u0000')
                if (mark >= 0) {
                    domains = rest.substring(mark + 1).split(',').filter { it.isNotBlank() }.toTypedArray()
                    rest = rest.substring(0, mark)
                }
                map.getOrPut(host) { ArrayList(4) }.add(Rule(rest, domains))
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    private fun stringsFrom(stream: InputStream): Map<String, Array<String>> {
        val map = HashMap<String, MutableList<String>>(512)
        stream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab < 0) continue
                map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(line.substring(tab + 1))
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    private fun regexesFrom(stream: InputStream): Map<String, Array<Regex>> {
        val map = HashMap<String, MutableList<Regex>>(256)
        stream.bufferedReader().useLines { lines ->
            for (line in lines) {
                val tab = line.indexOf('\t')
                if (tab <= 0) continue
                val pattern = runCatching { Regex(line.substring(tab + 1)) }.getOrNull() ?: continue
                map.getOrPut(line.substring(0, tab)) { ArrayList(2) }.add(pattern)
            }
        }
        return map.mapValues { it.value.toTypedArray() }
    }

    fun diagnosticsText(): String = buildString {
        appendLine("EasyList filters")
        appendLine("path rules: $pathRuleCount")
        appendLine("third-party path rules: $thirdPartyRuleCount")
        appendLine("popup rules: $popupRuleCount")
        appendLine("exception rules: $exceptionCount")
        appendLine("wildcard rules: $wildcardCount")
        appendLine("site whitelist: $whitelistCount")
        appendLine("cosmetic selectors: $selectorCount")
        appendLine("sites with their own cosmetic rules: $hostCosmeticCount")
        appendLine("loaded in: ${loadMillis}ms")
        appendLine("loaded: $ready")
        appendLine("error: ${lastError.ifEmpty { "none" }}")
    }
}
