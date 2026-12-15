package maro.minimal.crash

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The last uncaught exception, written to the app's own storage so it survives the crash. */
object CrashLog {

    private const val FILE = "last-crash.txt"

    fun file(context: Context): File = File(context.filesDir, FILE)

    fun has(context: Context): Boolean = file(context).let { it.exists() && it.length() > 0 }

    fun write(context: Context, thread: Thread, error: Throwable) {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val text = buildString {
            appendLine("Minimal crash")
            appendLine("time: $stamp")
            appendLine("thread: ${thread.name}")
            appendLine("device: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}, API ${android.os.Build.VERSION.SDK_INT}")
            appendLine()
            appendLine(error.stackTraceToString())
        }
        file(context).writeText(text)
    }

    fun read(context: Context): String = runCatching { file(context).readText() }.getOrDefault("")

    fun clear(context: Context) {
        runCatching { file(context).delete() }
    }
}
