package maro.minimal

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import maro.minimal.browser.BrowserViewModel
import maro.minimal.browser.Store
import maro.minimal.browser.ThemeChoice
import maro.minimal.ui.BrowserScreen
import maro.minimal.ui.theme.MinimalTheme

class MainActivity : ComponentActivity() {

    private val browser: BrowserViewModel by viewModels()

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
                BrowserScreen(browser)
            }
        }
        intent?.dataString?.let(browser::openFromIntent)
        if (intent?.getBooleanExtra(EXTRA_OPEN_DOWNLOADS, false) == true) browser.openDownloads()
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
