package maro.minimal.browser

import java.net.URI
import java.net.URLEncoder

object Urls {

    private const val SEARCH = "https://www.google.com/search?q="

    /** What the address bar shows: no scheme, no "www.". */
    fun display(url: String): String = url
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .trimEnd('/')

    fun host(url: String): String = runCatching {
        val u = URI(if (url.contains("://")) url else "https://$url")
        u.host?.removePrefix("www.") ?: ""
    }.getOrDefault("")

    /** Typed text -> something to load. A bare host gets https, anything else is a search. */
    fun normalize(input: String): String {
        val text = input.trim()
        if (text.isEmpty()) return ""
        if (text.startsWith("http://") || text.startsWith("https://") ||
            text.startsWith("about:") || text.startsWith("file:")
        ) return text
        val looksLikeHost = !text.contains(' ') && text.contains('.') && !text.endsWith('.')
        return if (looksLikeHost) "https://$text" else SEARCH + URLEncoder.encode(text, "UTF-8")
    }

    fun isWeb(url: String) = url.startsWith("http://") || url.startsWith("https://")
}
