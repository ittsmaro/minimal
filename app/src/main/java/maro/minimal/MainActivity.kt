package maro.minimal

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import maro.minimal.browser.BrowserViewModel
import maro.minimal.browser.Store
import maro.minimal.browser.ThemeChoice
import maro.minimal.ui.LockScreen
import maro.minimal.ui.BrowserScreen
import maro.minimal.ui.theme.MinimalTheme

class MainActivity : ComponentActivity() {

    private val browser: BrowserViewModel by viewModels()

    private var locked by androidx.compose.runtime.mutableStateOf(false)
    private var leftAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MinimalTheme(
                dark = when (Store.theme) {
                    ThemeChoice.System -> isSystemInDarkTheme()
                    ThemeChoice.Light -> false
                    ThemeChoice.Dark -> true
                },
            ) {
                if (locked) {
                    LockScreen(onUnlocked = { locked = false })
                } else {
                    BrowserScreen(browser)
                }
            }
        }
        locked = Store.lockEnabled
        intent?.dataString?.let(browser::openFromIntent)
        if (intent?.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false) == true) browser.openDownloads()
    }

    /**
     * Leaving the app while a video is fullscreen puts it in a picture-in-picture window
     * instead of killing the playback. Audio keeps playing on the way out for the same
     * reason: nothing here pauses the WebView.
     */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val tab = browser.active ?: return
        if (tab.customView == null) return
        runCatching {
            enterPictureInPictureMode(
                android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(16, 9))
                    .build()
            )
        }
    }

    override fun onStop() {
        super.onStop()
        leftAt = System.currentTimeMillis()
        if (Store.wipeOnExit) {
            runCatching {
                Store.clearHistory(this)
                android.webkit.CookieManager.getInstance().removeAllCookies(null)
                android.webkit.CookieManager.getInstance().flush()
                android.webkit.WebStorage.getInstance().deleteAllData()
                android.webkit.WebView(this).clearCache(true)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // A short trip out (a permission prompt, the file picker) must not ask for the PIN
        // again; a real absence does.
        if (Store.lockEnabled && leftAt > 0 && System.currentTimeMillis() - leftAt > 15_000) {
            locked = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.dataString?.let(browser::openFromIntent)
        if (intent.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false)) browser.openDownloads()
    }

    companion object {
        const val EXTRA_OPEN_DOWNLOADS = "open_downloads"
    }
}
