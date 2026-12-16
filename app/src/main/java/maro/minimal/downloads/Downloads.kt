package maro.minimal.downloads

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.mutableStateListOf
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * The download engine.
 *
 * A file is split into up to four byte ranges that download in parallel, each written at its
 * own offset in a temporary file, then copied once into the folder the user picked. Pausing
 * keeps the temporary file and remembers how far each range got, so resuming asks the server
 * for the rest of each range instead of starting over.
 *
 * Every failure is recorded on the item: a download never disappears without saying why.
 */
object Downloads {

    enum class Status { Queued, Running, Paused, Done, Failed }

    data class Part(val start: Long, val end: Long, val written: Long)

    data class Item(
        val id: String,
        val url: String,
        val name: String,
        val mime: String,
        val total: Long = -1L,
        val done: Long = 0L,
        val status: Status = Status.Queued,
        val parts: List<Part> = emptyList(),
        val error: String? = null,
        val tree: String? = null,
        val uri: String? = null,
        val path: String? = null,
        val cookie: String = "",
        val ua: String = "",
        val etag: String = "",
        val lastModified: String = "",
        val created: Long = System.currentTimeMillis(),
    ) {
        val fraction: Float
            get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    /** Below this a split costs more than it saves. */
    const val MIN_SPLIT = 1024L * 1024L
    const val MAX_PARTS = 4

    val items = mutableStateListOf<Item>()

    var folder: String? = null
        private set

    /** Called whenever the set of running downloads changes, so the service can follow. */
    var onActiveChanged: (() -> Unit)? = null

    /** Called once when a file finishes, so the app can say so. */
    var onFinished: ((Item) -> Unit)? = null

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val conns = ConcurrentHashMap<String, MutableList<HttpURLConnection>>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val liveParts = ConcurrentHashMap<String, List<Part>>()
    private val writtenArr = ConcurrentHashMap<String, LongArray>()

    private var app: Context? = null
    private var seq = 0

    // ---- setup ----

    fun init(context: Context) {
        if (app != null) return
        val ctx = context.applicationContext
        app = ctx
        val prefs = prefs(ctx)
        folder = prefs.getString(KEY_FOLDER, null)
        val raw = prefs.getString(KEY_ITEMS, null) ?: return
        val restored = runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i ->
                val o = array.optJSONObject(i) ?: return@mapNotNull null
                decode(o)
            }
        }.getOrDefault(emptyList())
        synchronized(lock) {
            items.clear()
            // Anything that was running when the process died is paused, not lost.
            restored.forEach {
                items.add(
                    if (it.status == Status.Running || it.status == Status.Queued) {
                        it.copy(status = Status.Paused)
                    } else {
                        it
                    }
                )
            }
            seq = restored.size
        }
    }

    /**
     * The folder permission can be taken away between launches. Rather than failing every
     * download, the folder is dropped and the next file goes to app storage, which needs
     * no permission at all.
     */
    fun hasFolderAccess(context: Context): Boolean {
        val tree = folder ?: return false
        val uri = Uri.parse(tree)
        return context.contentResolver.persistedUriPermissions.any {
            it.uri == uri && it.isWritePermission
        }
    }

    fun forgetFolder(context: Context) {
        folder = null
        prefs(context).edit().remove(KEY_FOLDER).apply()
    }

    fun setFolder(context: Context, tree: Uri?) {
        if (tree == null) return
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                tree,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        folder = tree.toString()
        prefs(context).edit().putString(KEY_FOLDER, folder).apply()
    }

    /** A short, human name for the folder, for the downloads header. */
    fun folderLabel(context: Context): String? {
        val tree = folder ?: return null
        val uri = Uri.parse(tree)
        val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return tree
        val tail = id.substringAfterLast(':').ifBlank { id.substringAfterLast('/') }
        return tail.ifBlank { "Downloads" }
    }

    fun activeCount(): Int = items.count { it.status == Status.Running }

    // ---- queue ----

    fun enqueue(
        context: Context,
        url: String,
        name: String?,
        mime: String?,
        disposition: String?,
        length: Long,
        cookie: String = "",
        ua: String = "",
    ): String {
        init(context)
        val resolvedMime = normalizeMime(mime, disposition, url)
        val resolvedName = nameFor(url, disposition, resolvedMime)
        val id = "d" + (++seq) + "-" + System.currentTimeMillis().toString(36)
        val item = Item(
            id = id,
            url = url,
            name = resolvedName,
            mime = resolvedMime,
            total = if (length > 0) length else -1L,
            cookie = cookie,
            ua = ua,
            tree = folder,
        )
        synchronized(lock) { items.add(0, item) }
        persist(context)
        start(id)
        return id
    }

    fun start(id: String) {
        val ctx = app ?: return
        val item = find(id) ?: return
        if (item.status == Status.Running || item.status == Status.Done) return
        pauseFlags[id] = false
        update(id) { it.copy(status = Status.Running, error = null) }
        val job = scope.launch {
            try {
                transfer(ctx, id)
            } catch (p: Paused) {
                snapshot(id)
                update(id) { it.copy(status = Status.Paused) }
            } catch (t: Throwable) {
                snapshot(id)
                update(id) {
                    it.copy(
                        status = Status.Failed,
                        error = t.message?.takeIf { m -> m.isNotBlank() } ?: t.javaClass.simpleName,
                    )
                }
            } finally {
                jobs.remove(id)
                conns.remove(id)
                persist(ctx)
                onActiveChanged?.invoke()
            }
        }
        jobs[id] = job
        onActiveChanged?.invoke()
    }

    fun pause(id: String) {
        pauseFlags[id] = true
        // Copy under the lock: the part threads remove their own connections as they end.
        synchronized(conns) { conns[id]?.toList().orEmpty() }
            .forEach { runCatching { it.disconnect() } }
        update(id) { if (it.status == Status.Running) it.copy(status = Status.Paused) else it }
        snapshot(id)
        app?.let { persist(it) }
    }

    fun resume(id: String) {
        start(id)
    }

    /** Forget the download. The file on disk goes only when he says so. */
    fun remove(context: Context, id: String, deleteFile: Boolean = true) {
        pauseFlags[id] = true
        synchronized(conns) { conns[id]?.toList().orEmpty() }
            .forEach { runCatching { it.disconnect() } }
        jobs.remove(id)?.cancel()
        val item = find(id)
        runCatching { tmpFile(context, id).delete() }
        if (deleteFile && item != null) {
            runCatching {
                when {
                    item.uri != null -> DocumentsContract.deleteDocument(
                        context.contentResolver,
                        Uri.parse(item.uri),
                    )
                    item.path != null -> File(item.path).delete()
                }
            }
        }
        synchronized(lock) { items.removeAll { it.id == id } }
        liveParts.remove(id)
        writtenArr.remove(id)
        persist(context)
        onActiveChanged?.invoke()
    }

    fun retry(context: Context, id: String) {
        runCatching { tmpFile(context, id).delete() }
        liveParts.remove(id)
        writtenArr.remove(id)
        update(id) { it.copy(parts = emptyList(), done = 0, total = -1, error = null) }
        start(id)
    }

    fun open(context: Context, item: Item) {
        val intent = when {
            item.uri != null -> Intent(Intent.ACTION_VIEW, Uri.parse(item.uri))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            item.path != null -> {
                val file = File(item.path)
                if (!file.exists()) return
                val uri = runCatching {
                    FileProvider.getUriForFile(context, context.packageName + ".files", file)
                }.getOrNull() ?: return
                Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            else -> return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.setDataAndType(intent.data, item.mime)
        runCatching { context.startActivity(intent) }
    }

    // ---- the transfer ----

    private suspend fun transfer(ctx: Context, id: String) {
        val item = find(id) ?: return
        val tmp = tmpFile(ctx, id)
        tmp.parentFile?.mkdirs()

        var parts = liveParts[id] ?: item.parts
        var total = item.total

        if (parts.isEmpty()) {
            val probe = probe(item)
            total = probe.length
            parts = if (probe.ranges && total >= MIN_SPLIT) split(total) else listOf(
                Part(0, if (total > 0) total - 1 else -1L, 0),
            )
            update(id) {
                it.copy(
                    total = total,
                    parts = parts,
                    etag = if (it.etag.isBlank()) probe.etag else it.etag,
                    lastModified = if (it.lastModified.isBlank()) probe.lastModified else it.lastModified,
                )
            }
            liveParts[id] = parts
        }

        val array = LongArray(parts.size) { parts[it].written }
        writtenArr[id] = array
        val done = AtomicLong(array.sum())
        update(id) { it.copy(done = done.get()) }

        RandomAccessFile(tmp, "rw").use { raf ->
            if (total > 0) raf.setLength(total)
            var attemptParts = parts
            var attemptArray = array
            var attemptDone = done
            try {
                coroutineScope {
                    attemptParts.forEachIndexed { index, part ->
                        launch(Dispatchers.IO) {
                            fetchPart(ctx, id, item, index, part, raf, attemptArray, attemptDone, total)
                        }
                    }
                }
            } catch (ignored: Changed) {
                // The file changed on the server while it was paused: start it again.
                raf.setLength(0)
                val single = listOf(Part(0, if (total > 0) total - 1 else -1L, 0))
                val fresh = LongArray(1)
                val freshDone = AtomicLong(0)
                liveParts[id] = single
                writtenArr[id] = fresh
                attemptParts = single
                attemptArray = fresh
                attemptDone = freshDone
                update(id) { it.copy(parts = single, done = 0) }
                fetchPart(ctx, id, item, 0, single[0], raf, fresh, freshDone, total)
            } catch (ignored: RangeUnsupported) {
                // A server that advertises ranges but ignores them. Start over as one stream.
                raf.setLength(0)
                val single = listOf(Part(0, if (total > 0) total - 1 else -1L, 0))
                val fresh = LongArray(1)
                val freshDone = AtomicLong(0)
                liveParts[id] = single
                writtenArr[id] = fresh
                attemptParts = single
                attemptArray = fresh
                attemptDone = freshDone
                update(id) { it.copy(parts = single, done = 0) }
                fetchPart(ctx, id, item, 0, single[0], raf, fresh, freshDone, total)
            }
            liveParts[id] = attemptParts.mapIndexed { i, p -> p.copy(written = attemptArray[i]) }
            val got = attemptDone.get()
            if (total > 0 && got < total) {
                throw IOException("stopped at " + got + " of " + total)
            }
            raf.close()
            finish(ctx, id, item.copy(total = total), tmp)
        }
    }

    private fun fetchPart(
        ctx: Context,
        id: String,
        item: Item,
        index: Int,
        part: Part,
        raf: RandomAccessFile,
        written: LongArray,
        done: AtomicLong,
        total: Long,
    ) {
        var start = part.start + written[index]
        val end = part.end
        if (end >= 0 && start > end) return
        val connection = open(item)
        synchronized(conns) {
            conns.getOrPut(id) { mutableListOf() }.add(connection)
        }
        try {
            if (end >= 0) {
                connection.setRequestProperty("Range", "bytes=" + start + "-" + end)
            } else if (start > 0) {
                connection.setRequestProperty("Range", "bytes=" + start + "-")
            }
            // A resumed file is only resumed if the server still has the same file. With
            // If-Range the server answers 206 when it matches, and 200 with the whole new
            // body when it does not, which is exactly the case we must not append to.
            val validator = item.etag.ifBlank { item.lastModified }
            if (start > 0 && validator.isNotBlank()) {
                connection.setRequestProperty("If-Range", validator)
            }
            connection.connectTimeout = 20000
            connection.readTimeout = 30000
            val code = connection.responseCode
            if (code == 416) {
                // The range is already on disk.
                if (end >= 0) {
                    val have = end - part.start + 1 - written[index]
                    if (have > 0) {
                        written[index] += have
                        done.addAndGet(have)
                    }
                }
                return
            }
            if (code !in 200..299) throw IOException("HTTP " + code)
            if (code == 200 && start > 0) {
                throw if (validator.isNotBlank()) Changed() else RangeUnsupported()
            }
            val input: InputStream = connection.inputStream
            val channel = raf.channel
            val buffer = ByteArray(64 * 1024)
            var position = start
            var lastTick = System.currentTimeMillis()
            var lastPersist = lastTick
            try {
                while (true) {
                    if (pauseFlags[id] == true) throw Paused()
                    val read = try {
                        input.read(buffer)
                    } catch (e: IOException) {
                        // Pausing closes the socket under the read; that is not a failure.
                        if (pauseFlags[id] == true) throw Paused() else throw e
                    }
                    if (read < 0) break
                    var slice = ByteBuffer.wrap(buffer, 0, read)
                    while (slice.hasRemaining()) {
                        position += channel.write(slice, position)
                    }
                    written[index] += read.toLong()
                    done.addAndGet(read.toLong())
                    val now = System.currentTimeMillis()
                    if (now - lastTick > 250) {
                        lastTick = now
                        val snapshotDone = done.get()
                        update(id) { it.copy(done = snapshotDone) }
                        if (now - lastPersist > 4000) {
                            lastPersist = now
                            app?.let { persist(it) }
                        }
                    }
                }
            } finally {
                runCatching { input.close() }
            }
        } finally {
            synchronized(conns) { conns[id]?.remove(connection) }
            runCatching { connection.disconnect() }
        }
    }

    private fun finish(ctx: Context, id: String, item: Item, tmp: File) {
        val size = if (tmp.exists()) tmp.length() else 0L
        var uri: String? = null
        var path: String? = null
        val tree = item.tree ?: folder
        if (tree != null) {
            val saved = saveToTree(ctx, Uri.parse(tree), item, tmp)
            if (saved != null) uri = saved.toString()
        }
        if (uri == null) {
            val dir = ctx.getExternalFilesDir("Download")
                ?: File(ctx.filesDir, "downloads").apply { mkdirs() }
            val target = uniqueFile(dir, item.name)
            tmp.copyTo(target, overwrite = true)
            path = target.absolutePath
        }
        runCatching { tmp.delete() }
        update(id) {
            it.copy(
                status = Status.Done,
                done = if (item.total > 0) item.total else size,
                total = if (item.total > 0) item.total else size,
                uri = uri,
                path = path,
                error = null,
            )
        }
        liveParts.remove(id)
        writtenArr.remove(id)
        find(id)?.let { done -> onFinished?.invoke(done) }
    }

    private fun saveToTree(ctx: Context, tree: Uri, item: Item, tmp: File): Uri? {
        return runCatching {
            val resolver = ctx.contentResolver
            val parent = DocumentsContract.buildDocumentUriUsingTree(
                tree,
                DocumentsContract.getTreeDocumentId(tree),
            )
            val created = DocumentsContract.createDocument(resolver, parent, item.mime, item.name)
                ?: return null
            resolver.openOutputStream(created, "w")?.use { out ->
                tmp.inputStream().use { it.copyTo(out) }
            } ?: return null
            created
        }.getOrNull()
    }

    private fun uniqueFile(dir: File, name: String): File {
        var candidate = File(dir, name)
        if (!candidate.exists()) return candidate
        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var n = 1
        while (candidate.exists()) {
            candidate = File(dir, base + " (" + n + ")" + ext)
            n++
        }
        return candidate
    }

    private class Probe(
        val length: Long,
        val ranges: Boolean,
        val etag: String,
        val lastModified: String,
    )

    private fun probe(item: Item): Probe {
        val connection = open(item)
        return try {
            connection.setRequestProperty("Range", "bytes=0-0")
            connection.connectTimeout = 20000
            connection.readTimeout = 20000
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP " + code)
            val ranges = connection.getHeaderField("Accept-Ranges")?.contains("bytes", true) == true
            val etag = connection.getHeaderField("ETag").orEmpty()
            val lastModified = connection.getHeaderField("Last-Modified").orEmpty()
            val length = when (code) {
                206 -> {
                    val range = connection.getHeaderField("Content-Range") ?: ""
                    range.substringAfterLast('/', "0").trim().toLongOrNull() ?: -1L
                }
                else -> connection.contentLengthLong
            }
            Probe(length, ranges || code == 206, etag, lastModified)
        } finally {
            runCatching { connection.disconnect() }
        }
    }

    private fun split(total: Long): List<Part> {
        val count = minOf(MAX_PARTS.toLong(), (total / MIN_SPLIT).coerceAtLeast(1)).toInt()
        val size = total / count
        return (0 until count).map { i ->
            val start = i * size
            val end = if (i == count - 1) total - 1 else (start + size - 1)
            Part(start, end, 0)
        }
    }

    private fun open(item: Item): HttpURLConnection {
        val connection = URL(item.url).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = true
        connection.requestMethod = "GET"
        if (item.cookie.isNotBlank()) connection.setRequestProperty("Cookie", item.cookie)
        if (item.ua.isNotBlank()) connection.setRequestProperty("User-Agent", item.ua)
        connection.setRequestProperty("Accept-Encoding", "identity")
        return connection
    }

    // ---- state helpers ----

    private fun find(id: String): Item? = synchronized(lock) { items.firstOrNull { it.id == id } }

    private fun update(id: String, change: (Item) -> Item) {
        synchronized(lock) {
            val index = items.indexOfFirst { it.id == id }
            if (index >= 0) items[index] = change(items[index])
        }
    }

    /** Writes the live per-range progress back onto the item so a resume continues. */
    private fun snapshot(id: String) {
        val parts = liveParts[id] ?: return
        val array = writtenArr[id] ?: return
        val updated = parts.mapIndexed { i, part -> part.copy(written = if (i < array.size) array[i] else part.written) }
        liveParts[id] = updated
        update(id) { it.copy(parts = updated, done = updated.sumOf { it.written }) }
    }

    private class Paused : IOException("paused")
    private class Changed : IOException("file changed on the server")
    private class RangeUnsupported : IOException("range unsupported")

    // ---- names and types ----

    fun nameFor(url: String, disposition: String?, mime: String): String {
        val fromHeader = disposition?.let { header ->
            val star = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE).find(header)
            if (star != null) {
                decode(star.groupValues[1].trim().trim('"'))
            } else {
                Regex("filename=\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(header)?.groupValues?.get(1)
                    ?: Regex("filename=([^;]+)", RegexOption.IGNORE_CASE).find(header)?.groupValues?.get(1)?.trim()
            }
        }?.takeIf { it.isNotBlank() }
        val candidate = fromHeader ?: run {
            val path = runCatching { Uri.parse(url).lastPathSegment }.getOrNull()
            path?.takeIf { it.isNotBlank() }
        } ?: ("download-" + System.currentTimeMillis())
        val safe = candidate
            .substringAfterLast('/')
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001f]"), "-")
            .trim()
            .take(120)
        val base = safe.ifBlank { "download-" + System.currentTimeMillis() }
        return if (base.contains('.')) base else base + extensionFor(mime)
    }

    fun extensionFor(mime: String): String = when (mime.lowercase().substringBefore(';').trim()) {
        "image/jpeg" -> ".jpg"
        "image/png" -> ".png"
        "image/webp" -> ".webp"
        "image/gif" -> ".gif"
        "video/mp4" -> ".mp4"
        "audio/mpeg" -> ".mp3"
        "audio/mp4", "audio/aac" -> ".m4a"
        "application/pdf" -> ".pdf"
        "application/zip" -> ".zip"
        "text/html" -> ".html"
        "text/plain" -> ".txt"
        "application/json" -> ".json"
        "application/vnd.android.package-archive" -> ".apk"
        else -> ""
    }

    fun normalizeMime(mime: String?, disposition: String?, url: String): String {
        val given = mime?.substringBefore(';')?.trim()?.lowercase()
        if (!given.isNullOrBlank() && given != "application/octet-stream" && given != "binary/octet-stream") {
            return given
        }
        val name = (disposition ?: url).lowercase()
        return when {
            name.contains(".pdf") -> "application/pdf"
            name.contains(".zip") -> "application/zip"
            name.contains(".apk") -> "application/vnd.android.package-archive"
            name.contains(".jpg") || name.contains(".jpeg") -> "image/jpeg"
            name.contains(".png") -> "image/png"
            name.contains(".gif") -> "image/gif"
            name.contains(".webp") -> "image/webp"
            name.contains(".mp4") -> "video/mp4"
            name.contains(".mp3") -> "audio/mpeg"
            name.contains(".m4a") -> "audio/mp4"
            name.contains(".txt") -> "text/plain"
            name.contains(".html") -> "text/html"
            else -> "application/octet-stream"
        }
    }

    private fun decode(value: String): String = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

    fun tmpFile(context: Context, id: String): File = File(File(context.cacheDir, "dl"), id + ".part")

    // ---- persistence ----

    private const val KEY_FOLDER = "folder"
    private const val KEY_ITEMS = "items"

    private fun prefs(context: Context) =
        context.getSharedPreferences("downloads", Context.MODE_PRIVATE)

    private fun persist(context: Context) {
        val array = JSONArray()
        synchronized(lock) {
            items.forEach { array.put(encode(it)) }
        }
        runCatching { prefs(context).edit().putString(KEY_ITEMS, array.toString()).apply() }
    }

    private fun encode(item: Item): JSONObject = JSONObject().apply {
        put("id", item.id)
        put("url", item.url)
        put("name", item.name)
        put("mime", item.mime)
        put("total", item.total)
        put("done", item.done)
        put("status", item.status.name)
        put("error", item.error)
        put("tree", item.tree)
        put("uri", item.uri)
        put("path", item.path)
        put("cookie", item.cookie)
        put("ua", item.ua)
        put("etag", item.etag)
        put("lastModified", item.lastModified)
        put("created", item.created)
        put("parts", JSONArray().apply {
            item.parts.forEach { part ->
                put(JSONArray().put(part.start).put(part.end).put(part.written))
            }
        })
    }

    private fun decode(o: JSONObject): Item {
        val parts = mutableListOf<Part>()
        o.optJSONArray("parts")?.let { array ->
            for (i in 0 until array.length()) {
                val p = array.optJSONArray(i) ?: continue
                parts.add(Part(p.optLong(0), p.optLong(1), p.optLong(2)))
            }
        }
        return Item(
            id = o.getString("id"),
            url = o.getString("url"),
            name = o.optString("name", "download"),
            mime = o.optString("mime", "application/octet-stream"),
            total = o.optLong("total", -1),
            done = o.optLong("done", 0),
            status = runCatching { Status.valueOf(o.optString("status", "Paused")) }.getOrDefault(Status.Paused),
            parts = parts,
            error = o.optString("error").takeIf { it.isNotBlank() && it != "null" },
            tree = o.optString("tree").takeIf { it.isNotBlank() && it != "null" },
            uri = o.optString("uri").takeIf { it.isNotBlank() && it != "null" },
            path = o.optString("path").takeIf { it.isNotBlank() && it != "null" },
            cookie = o.optString("cookie"),
            ua = o.optString("ua"),
            etag = o.optString("etag"),
            lastModified = o.optString("lastModified"),
            created = o.optLong("created", System.currentTimeMillis()),
        )
    }
}
