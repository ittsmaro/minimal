package maro.minimal.browser

import android.content.Intent
import android.net.Uri
import android.webkit.ValueCallback
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * The bridge between a page's file input and the system picker.
 *
 * A page can only wait on one picker at a time, so a second request cancels the first with
 * null. That is what the WebView contract expects: every callback is answered exactly once,
 * or the page hangs with a disabled input.
 */
object FileChooser {

    data class Request(val accept: List<String>, val multiple: Boolean)

    private var callback: ValueCallback<Array<Uri>>? = null
    private val queue = Channel<Request>(Channel.BUFFERED)

    val requests = queue.receiveAsFlow()

    fun ask(accept: List<String>, multiple: Boolean, cb: ValueCallback<Array<Uri>>): Boolean {
        callback?.onReceiveValue(null)
        callback = cb
        return queue.trySend(Request(accept, multiple)).isSuccess
    }

    fun deliver(uris: List<Uri>) {
        val cb = callback ?: return
        callback = null
        cb.onReceiveValue(if (uris.isEmpty()) null else uris.toTypedArray())
    }

    fun intentFor(request: Request): Intent {
        val types = request.accept.map { mimeFor(it) }.filter { it.isNotBlank() }.distinct()
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        when {
            types.isEmpty() -> intent.type = "*/*"
            types.size == 1 -> intent.type = types.first()
            else -> {
                intent.type = "*/*"
                intent.putExtra(Intent.EXTRA_MIME_TYPES, types.toTypedArray())
            }
        }
        if (request.multiple) intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        return intent
    }

    /** Pages send either a mime type or a file extension, and both mean the same thing. */
    fun mimeFor(accept: String): String {
        val value = accept.trim().lowercase()
        if (value.isEmpty() || value == "*" || value == "*/*") return "*/*"
        if (value.contains('/')) return value
        return when (value.trimStart('.')) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "heic" -> "image/heic"
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "zip" -> "application/zip"
            "mp4" -> "video/mp4"
            "mov" -> "video/quicktime"
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "wav" -> "audio/wav"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            else -> "*/*"
        }
    }

    /** Reads whatever the picker returned, single or multiple. */
    fun extract(data: Intent?): List<Uri> {
        if (data == null) return emptyList()
        val clip = data.clipData
        if (clip != null && clip.itemCount > 0) {
            return (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
        }
        return listOfNotNull(data.data)
    }
}
