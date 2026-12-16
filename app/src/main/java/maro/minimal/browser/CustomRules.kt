package maro.minimal.browser

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * His own blocklist, on top of the shipped ones.
 *
 * Two syntaxes, both common: hosts-file lines (`0.0.0.0 ads.example.com`, or a bare domain)
 * and ABP host rules (`||ads.example.com^`, with an optional path). Imported from a URL or
 * pasted in, and consulted in the same place the shipped lists are.
 */
object CustomRules {

    val domains = mutableStateListOf<String>()
    val paths = mutableStateListOf<String>()

    private var dir: File? = null

    fun init(context: Context) {
        val root = File(context.filesDir, "store").apply { mkdirs() }
        if (dir?.absolutePath == root.absolutePath) return
        dir = root
        val file = File(root, "custom-rules.json")
        if (!file.exists()) return
        runCatching {
            val json = org.json.JSONObject(file.readText())
            domains.clear()
            paths.clear()
            json.optJSONArray("domains")?.let { a -> for (i in 0 until a.length()) domains.add(a.optString(i)) }
            json.optJSONArray("paths")?.let { a -> for (i in 0 until a.length()) paths.add(a.optString(i)) }
        }
    }

    private fun save(context: Context) {
        val root = dir ?: return
        val json = org.json.JSONObject()
            .put("domains", JSONArray().apply { domains.forEach { put(it) } })
            .put("paths", JSONArray().apply { paths.forEach { put(it) } })
        runCatching { File(root, "custom-rules.json").writeText(json.toString()) }
    }

    /** Parses either syntax and returns how many new rules were added. */
    fun addFromText(context: Context, text: String): Int {
        var added = 0
        for (raw in text.lineSequence()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("#") || line.startsWith("[")) continue
            if (line.startsWith("@@")) continue
            if (line.startsWith("||")) {
                val body = line.removePrefix("||")
                val host = body.substringBefore('^').substringBefore('/').lowercase()
                val path = if (body.contains('/')) "/" + body.substringAfter('/').substringBefore('$').trimEnd('^', '|') else ""
                if (host.contains('.')) {
                    if (path.length > 1) {
                        if (paths.add(host + "\t" + path)) added++
                    } else if (domains.add(host)) {
                        added++
                    }
                }
                continue
            }
            if (line.startsWith("/")) continue
            val parts = line.split(' ', '\t').filter { it.isNotBlank() }
            val host = parts.lastOrNull()?.lowercase() ?: continue
            if (host.contains('.') && !host.contains('/') && domains.add(host)) added++
        }
        if (added > 0) save(context)
        return added
    }

    /** Blocking; call off the main thread. */
    fun fetch(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15000
        connection.readTimeout = 20000
        return connection.inputStream.bufferedReader().use { it.readText() }
    }

    fun clear(context: Context) {
        domains.clear()
        paths.clear()
        save(context)
    }

    /** An Adblock path rule: `*` is a wildcard, everything else has to appear as written. */
    private fun pathMatch(pattern: String, path: String): Boolean {
        if (!pattern.contains('*')) return path.contains(pattern)
        val parts = pattern.split('*').filter { it.isNotEmpty() }
        if (parts.isEmpty()) return true
        var at = 0
        for ((index, part) in parts.withIndex()) {
            val found = path.indexOf(part, at)
            if (found < 0) return false
            if (index == 0 && !pattern.startsWith("*") && found != 0) return false
            at = found + part.length
        }
        return !(!pattern.endsWith("*") && !path.endsWith(parts.last()))
    }

    fun isBlocked(host: String, path: String?): Boolean {
        if (domains.isEmpty() && paths.isEmpty()) return false
        val h = host.lowercase()
        var from = 0
        while (true) {
            val candidate = h.substring(from)
            if (domains.contains(candidate)) return true
            if (path != null) {
                for (rule in paths) {
                    val tab = rule.indexOf('\t')
                    if (tab <= 0) continue
                    if (rule.substring(0, tab) == candidate && pathMatch(rule.substring(tab + 1), path)) return true
                }
            }
            val dot = h.indexOf('.', from)
            if (dot < 0) return false
            from = dot + 1
            if (h.indexOf('.', from) < 0) return false
        }
    }
}
