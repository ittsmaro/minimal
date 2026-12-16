package maro.minimal.browser

/**
 * Popups and script-driven redirects.
 *
 * The WebView itself is told not to allow new windows at all, which removes `window.open`.
 * What is left is the page navigating *this* tab somewhere he did not ask to go: an ad
 * link that hijacks the tap, or a redirect fired by a script on load. The one signal that
 * separates those from a real tap is the request's gesture flag, so a main-frame
 * navigation to another site without a gesture, and outside a short grace window after
 * his last real tap, is blocked.
 *
 * The grace window matters: a short link, an auth bounce, or a meta refresh after a tap
 * all arrive without their own gesture, and blocking those would break real browsing.
 * Everything blocked is counted and kept, so the diagnostics can show exactly what this
 * took away if it ever takes away something real.
 */
object Popups {

    /** A navigation this soon after a real tap is treated as part of that tap. */
    const val GRACE_MS = 1500L

    private const val KEEP = 6

    @Volatile
    var blocked: Int = 0
        private set

    private val recent = ArrayDeque<String>()

    fun shouldBlock(
        fromHost: String,
        toHost: String,
        hasGesture: Boolean,
        lastGestureAt: Long,
        now: Long,
        popupRule: Boolean,
    ): Boolean {
        if (popupRule) return true
        if (hasGesture) return false
        if (fromHost.isBlank() || toHost.isBlank()) return false
        if (sameSite(fromHost, toHost)) return false
        return now - lastGestureAt > GRACE_MS
    }

    /** Two hosts are the same site when they share a registrable name. */
    fun sameSite(a: String, b: String): Boolean {
        val x = a.lowercase().removePrefix("www.")
        val y = b.lowercase().removePrefix("www.")
        if (x == y) return true
        return x.endsWith("." + y) || y.endsWith("." + x)
    }

    fun record(from: String, to: String, why: String) {
        blocked++
        synchronized(recent) {
            recent.addFirst(why + "  " + from + " -> " + to)
            while (recent.size > KEEP) recent.removeLast()
        }
    }

    fun reset() {
        blocked = 0
        synchronized(recent) { recent.clear() }
    }

    fun diagnosticsText(): String = buildString {
        appendLine("popups blocked: " + blocked)
        synchronized(recent) {
            recent.forEach { appendLine("  " + it) }
        }
    }
}
