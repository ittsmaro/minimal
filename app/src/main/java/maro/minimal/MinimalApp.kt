package maro.minimal

import android.app.Application
import maro.minimal.crash.CrashLog

class MinimalApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Keep the real exception from the next crash: the file is readable from the tab
        // grid, so a report can carry the stack trace instead of a guess.
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { CrashLog.write(this, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }
}
