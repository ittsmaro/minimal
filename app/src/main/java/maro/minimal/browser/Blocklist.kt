package maro.minimal.browser

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.util.Arrays
import java.util.zip.GZIPInputStream

/**
 * hBlock's domains-only list (https://hblock.molinero.dev/hosts_domains.txt), shipped
 * gzipped in assets and held in memory as 64-bit hashes.
 *
 * Why hashes: the list is about 509k domains. A HashSet<String> of that size costs tens
 * of megabytes on a phone; a sorted LongArray costs about 4 MB and a binary search per
 * lookup. FNV-1a 64 over the bytes gives a collision chance of roughly n^2 / 2^65, about
 * 1e-8 for this list, which is nothing for a request filter.
 *
 * Lifecycle: [load] runs once per launch. The first launch parses the asset and writes
 * the parsed table to files/blocklist.bin; later launches only read that file, so start
 * up does no parsing at all.
 *
 * Updating the list later: call [rebuild] with a new domains stream (a download, or a
 * new asset). It parses, swaps the live table and rewrites the cache atomically.
 */
object Blocklist {

    private const val TAG = "Blocklist"
    // Not named .gz on purpose: AGP's asset merger expands .gz assets, which would put the
    // 10.8 MB plain list in the APK and leave the code opening a file that is not there.
    private const val ASSET = "block.domains"
    private const val CACHE = "blocklist.bin"
    private const val MAGIC = 0x4D424C31       // "MBL1"
    private const val FORMAT = 1
    private const val SOURCE_VERSION = "oisd small + easylist hosts 2026-12-16"

    private const val FNV_OFFSET = -3750763034362895579L   // 0xCBF29CE484222325
    private const val FNV_PRIME = 1099511628211L           // 0x100000001B3

    @Volatile private var table: LongArray = LongArray(0)

    @Volatile var size: Int = 0
        private set

    @Volatile var ready: Boolean = false
        private set

    /** Why the last load failed, if it did. Empty means it did not. */
    @Volatile var lastError: String = ""
        private set

    @Volatile var loadMillis: Long = 0L
        private set

    /** True when a domain taken from the shipped list matches through the real matcher. */
    @Volatile var selfCheckPassed: Boolean = false
        private set

    @Volatile var loadedFrom: String = ""
        private set

    /** The first domain read from the shipped list: whatever the list holds, this one is in it. */
    @Volatile private var firstDomain: String = ""

    /** Exact hostname, or any parent domain. A bare TLD never matches. */
    fun isBlocked(host: String): Boolean {
        val t = table
        if (t.isEmpty()) return false
        val h = host.lowercase()
        var from = 0
        while (true) {
            if (Arrays.binarySearch(t, hashOf(h, from)) >= 0) return true
            val dot = h.indexOf('.', from)
            if (dot < 0) return false
            from = dot + 1
            if (h.indexOf('.', from) < 0) return false
        }
    }

    /** Test seam: install a small list so the matcher can be tested without the asset. */
    fun loadForTest(domains: List<String>) {
        val hashes = domains.map { hashOf(it.lowercase(), 0) }.toLongArray()
        hashes.sort()
        table = hashes
        size = hashes.size
        ready = true
    }

    /** Test seam: load synchronously so a JVM test can assert against the real list. */
    fun loadBlockingForTest(context: Context) {
        val cache = File(context.filesDir, CACHE)
        val cached = runCatching { readCache(cache) }.getOrNull()
        if (cached != null && cached.isNotEmpty()) {
            table = cached
            size = cached.size
            ready = true
            return
        }
        val built = runCatching { parse(context.assets.open(ASSET).use { GZIPInputStream(it) }) }
            .getOrElse { LongArray(0) }
        table = built
        size = built.size
        ready = true
        runCatching { writeCache(cache, built) }
    }

    suspend fun load(context: Context) = withContext(Dispatchers.IO) {
        if (ready) return@withContext
        val started = System.currentTimeMillis()
        val cache = File(context.filesDir, CACHE)
        val cached = runCatching { readCache(cache) }.getOrNull()
        if (cached != null && cached.isNotEmpty()) {
            install(cached, "cache")
            loadMillis = System.currentTimeMillis() - started
            selfCheckPassed = selfCheck()
            Log.i(TAG, "hBlock from cache: ${cached.size} domains, self-check=$selfCheckPassed")
            return@withContext
        }
        val built = try {
            parse(context.assets.open(ASSET).use { GZIPInputStream(it) })
        } catch (t: Throwable) {
            lastError = "${t.javaClass.simpleName}: ${t.message}"
            Log.e(TAG, "hBlock asset failed to load", t)
            LongArray(0)
        }
        install(built, "asset")
        loadMillis = System.currentTimeMillis() - started
        selfCheckPassed = selfCheck()
        Log.i(TAG, "hBlock: ${built.size} domains in ${loadMillis}ms, self-check=$selfCheckPassed, error=$lastError")
        runCatching { writeCache(cache, built) }
    }

    private fun install(data: LongArray, source: String) {
        table = data
        size = data.size
        ready = true
        loadedFrom = source
        if (data.isNotEmpty()) lastError = ""
    }

    /** Runs the real matcher against domains that are definitely in the shipped list. */
    fun selfCheck(): Boolean =
        firstDomain.isNotEmpty() && isBlocked(firstDomain) && !isBlocked("github.com")

    fun diagnosticsText(): String = buildString {
        appendLine("hBlock blocker")
        appendLine("domains: $size")
        appendLine("loaded from: $loadedFrom")
        appendLine("load time: ${loadMillis}ms")
        appendLine("self-check: ${if (selfCheckPassed) "passed" else "FAILED"}")
        appendLine("error: ${lastError.ifEmpty { "none" }}")
        appendLine("asset: $ASSET")
        appendLine()
        appendLine("checks:")
        appendLine("  $firstDomain (from the list) -> ${isBlocked(firstDomain)}")
        appendLine("  googlesyndication.com -> ${isBlocked("googlesyndication.com")}")
        appendLine("  github.com -> ${isBlocked("github.com")} (should be false)")
    }

    /** Loads a domains stream directly: used by tests, and by a future updater. */
    fun loadFrom(domains: InputStream) {
        val built = parse(domains)
        install(built, "stream")
        selfCheckPassed = selfCheck()
    }

    /** Seam for a future updater: parse a fresh list, swap it in, rewrite the cache. */
    suspend fun rebuild(context: Context, domains: InputStream): Int = withContext(Dispatchers.IO) {
        val built = parse(domains)
        table = built
        size = built.size
        ready = true
        runCatching { writeCache(File(context.filesDir, CACHE), built) }
        built.size
    }

    private fun parse(input: InputStream): LongArray {
        var buf = LongArray(1 shl 19)   // 524k slots, so today's list grows at most once
        var n = 0
        input.bufferedReader().useLines { lines ->
            for (raw in lines) {
                var line = raw.trim()
                if (line.isEmpty() || line.startsWith('#')) continue
                // OISD ships wildcard entries (*.example.com); the parent-domain walk already
                // covers subdomains, so the marker is stripped rather than kept.
                if (line.startsWith("*.")) line = line.substring(2)
                line = line.trimEnd('.').lowercase()
                if (line.isEmpty() || !line.contains('.')) continue
                if (firstDomain.isEmpty()) firstDomain = line
                if (n == buf.size) buf = buf.copyOf(buf.size * 2)
                buf[n++] = hashOf(line, 0)
            }
        }
        val sorted = buf.copyOf(n)
        sorted.sort()
        var w = 0
        for (i in sorted.indices) {
            if (i == 0 || sorted[i] != sorted[i - 1]) sorted[w++] = sorted[i]
        }
        return if (w == sorted.size) sorted else sorted.copyOf(w)
    }

    private fun readCache(file: File): LongArray? {
        if (!file.exists()) return null
        DataInputStream(file.inputStream().buffered()).use { input ->
            if (input.readInt() != MAGIC) return null
            if (input.readInt() != FORMAT) return null
            input.readUTF()                  // source version, informational
            val count = input.readInt()
            if (count <= 0 || count > 8_000_000) return null
            val out = LongArray(count)
            for (i in 0 until count) out[i] = input.readLong()
            return out
        }
    }

    private fun writeCache(file: File, data: LongArray) {
        if (data.isEmpty()) return
        val tmp = File(file.parentFile, file.name + ".tmp")
        DataOutputStream(tmp.outputStream().buffered()).use { out ->
            out.writeInt(MAGIC)
            out.writeInt(FORMAT)
            out.writeUTF(SOURCE_VERSION)
            out.writeInt(data.size)
            for (v in data) out.writeLong(v)
        }
        if (!tmp.renameTo(file)) {
            file.delete()
            tmp.renameTo(file)
        }
    }

    /** FNV-1a 64 over s[from until end], without allocating a substring. */
    private fun hashOf(s: String, from: Int): Long {
        var h = FNV_OFFSET
        var i = from
        while (i < s.length) {
            h = h xor (s[i].code.toLong() and 0xFF)
            h *= FNV_PRIME
            i++
        }
        return h
    }
}
