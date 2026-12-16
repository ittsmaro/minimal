package maro.minimal.browser

import android.Manifest
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * A page asking for the camera, the microphone or his location.
 *
 * The WebView grant is not the Android permission: the request has to be answered with the
 * Android runtime permission first, and only then granted to the page. Every request is
 * answered exactly once, or the page sits waiting forever.
 */
object WebPermissions {

    data class Ask(val android: Array<String>)

    private var resolve: ((Boolean) -> Unit)? = null
    private val queue = Channel<Ask>(Channel.BUFFERED)

    val asks = queue.receiveAsFlow()

    fun ask(request: PermissionRequest?): Boolean {
        if (request == null) return false
        val needed = request.resources.mapNotNull { androidFor(it) }.distinct()
        if (needed.isEmpty()) {
            runCatching { request.grant(request.resources) }
            return true
        }
        resolve?.invoke(false)
        resolve = { ok -> runCatching { if (ok) request.grant(request.resources) else request.deny() } }
        return queue.trySend(Ask(needed.toTypedArray())).isSuccess
    }

    /** Geolocation has its own callback in WebView; it gets the same runtime-permission path. */
    fun askGeolocation(
        origin: String?,
        callback: GeolocationPermissions.Callback?,
        retain: Boolean,
    ): Boolean {
        if (callback == null) return false
        resolve?.invoke(false)
        resolve = { ok -> runCatching { callback.invoke(origin, ok, retain) } }
        return queue.trySend(Ask(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION))).isSuccess
    }

    fun deliver(granted: Map<String, Boolean>) {
        val answer = resolve ?: return
        resolve = null
        answer(granted.isNotEmpty() && granted.values.all { it })
    }

    private fun androidFor(resource: String): String? = when (resource) {
        PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
        PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
        else -> null
    }
}
