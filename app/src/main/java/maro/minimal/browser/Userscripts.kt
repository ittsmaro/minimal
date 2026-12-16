package maro.minimal.browser

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Userscripts: a small piece of JavaScript that runs on the sites he chooses.
 *
 * The directive surface is deliberately small and honest: `@match` and `@include` decide
 * where a script runs, `@run-at document-start` or `document-idle` decides when, and
 * `@grant none` is the only grant we honour, because a WebView has no extension APIs to
 * grant. A script that asks for more still runs; it just does not get what it asked for.
 */
data class Userscript(
    val id: String,
    val name: String,
    val match: String,
    val runAt: String,
    val enabled: Boolean,
    val code: String,
)

object Userscripts {

    val all = mutableStateListOf<Userscript>()

    private var dir: File? = null
    private val cache = HashMap<String, Regex>()

    fun init(context: Context) {
        val root = File(context.filesDir, "store").apply { mkdirs() }
        if (dir?.absolutePath == root.absolutePath) return
        dir = root
        val file = File(root, "userscripts.json")
        if (!file.exists()) return
        runCatching {
            val array = JSONArray(file.readText())
            all.clear()
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                all.add(
                    Userscript(
                        id = o.optString("id"),
                        name = o.optString("name"),
                        match = o.optString("match", "*://*/*"),
                        runAt = o.optString("runAt", "document-idle"),
                        enabled = o.optBoolean("enabled", true),
                        code = o.optString("code"),
                    )
                )
            }
        }
    }

    fun save(context: Context) {
        val root = dir ?: return
        val array = JSONArray()
        all.forEach { script ->
            array.put(
                JSONObject()
                    .put("id", script.id)
                    .put("name", script.name)
                    .put("match", script.match)
                    .put("runAt", script.runAt)
                    .put("enabled", script.enabled)
                    .put("code", script.code)
            )
        }
        runCatching { File(root, "userscripts.json").writeText(array.toString()) }
    }

    fun add(context: Context, name: String, match: String, runAt: String, code: String) {
        if (code.isBlank()) return
        all.add(
            Userscript(
                id = "us" + System.currentTimeMillis().toString(36),
                name = name.ifBlank { "Userscript" },
                match = match.ifBlank { "*://*/*" },
                runAt = runAt,
                enabled = true,
                code = code,
            )
        )
        save(context)
    }

    fun setEnabled(context: Context, id: String, enabled: Boolean) {
        val index = all.indexOfFirst { it.id == id }
        if (index < 0) return
        all[index] = all[index].copy(enabled = enabled)
        save(context)
    }

    fun remove(context: Context, id: String) {
        all.removeAll { it.id == id }
        save(context)
    }

    /** The scripts that should run on this URL, in the order they were added. */
    fun forUrl(url: String, at: String): List<Userscript> =
        all.filter { it.enabled && it.runAt == at && matches(it.match, url) }

    /**
     * One script for the whole tab: each script's own code behind a runtime check of the
     * page URL. That is what lets a document-start script be registered once per WebView
     * and still only run where its @match says.
     */
    fun blob(runAt: String): String {
        val scripts = all.filter { it.enabled && it.runAt == runAt && it.code.isNotBlank() }
        if (scripts.isEmpty()) return ""
        val sb = StringBuilder("(function(){try{var u=location.href;")
        for (script in scripts) {
            val regex = toRegex(script.match)
            sb.append("if(/").append(regex).append("/.test(u)){try{").append(script.code).append("}catch(e){}}")
        }
        sb.append("}catch(e){}})()")
        return sb.toString()
    }

    fun matches(pattern: String, url: String): Boolean {
        if (pattern.isBlank()) return false
        val regex = cache.getOrPut(pattern) { Regex(toRegex(pattern)) }
        return regex.matches(url)
    }

    /** A match pattern becomes a regex anchored at both ends. */
    fun toRegex(pattern: String): String {
        val out = StringBuilder("^")
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            when {
                pattern.startsWith("*://", i) -> {
                    out.append("https?://")
                    i += 4
                }
                pattern.startsWith("*.", i) -> {
                    out.append("([^/]+\\.)*")
                    i += 2
                }
                c == '*' -> {
                    out.append(".*")
                    i++
                }
                c == '/' || c == '.' || c == '-' || c == '_' || c == ':' || c == '?' ||
                    c == '=' || c == '&' || c == '%' -> {
                    out.append('\\').append(c)
                    i++
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        return out.append("\$").toString()
    }
}
