package maro.minimal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import maro.minimal.ui.BrowserBar
import maro.minimal.ui.NewTabPage
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.MinimalTheme
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * Arabic snapshots with the Arabic locale set before Paparazzi builds its resource
 * configuration, so the strings really come from values-ar. Setting the locale inside a
 * test method is too late: the environment is already configured by then.
 */
class ScreensArTest {

    companion object {
        @JvmStatic
        @BeforeClass
        fun arabic() {
            Locale.setDefault(Locale("ar", "EG"))
        }
    }

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1024, screenHeight = 2216, density = Density.XXHIGH, softButtons = false, locale = "ar-rEG"),
        theme = "android:Theme.Material.NoActionBar",
    )

    private val sites = listOf(
        "مدى" to "https://mada.net",
        "الجزيرة" to "https://www.aljazeera.net",
        "ويكيبيديا" to "https://ar.wikipedia.org",
        "يوتيوب" to "https://m.youtube.com",
        "بريد" to "https://mail.google.com",
    )

    private fun render(dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        paparazzi.snapshot {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MinimalTheme(dark = dark) {
                    Box(Modifier.fillMaxSize().background(LocalMinimalColors.current.page)) { content() }
                }
            }
        }
    }

    @Test
    fun pillArabicLight() = render(false) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            BrowserBar(
                expand = 0f, title = "المدينة اللي تعلّمت أن تصمت", tabCount = 4, blockedCount = 14,
                canGoBack = true, address = "", addressVisible = false,
                focusRequester = FocusRequester(), onAddressChange = {}, onSubmit = {},
                onCancel = {}, onClear = {}, onBack = {}, onOpenAddress = {},
            )
        }
    }

    @Test
    fun barArabicExpanded() = render(false) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            BrowserBar(
                expand = 1f, title = "المدينة اللي تعلّمت أن تصمت", tabCount = 4, blockedCount = 14,
                canGoBack = true, address = "mada.net/مقالات", addressVisible = true,
                focusRequester = FocusRequester(), onAddressChange = {}, onSubmit = {},
                onCancel = {}, onClear = {}, onBack = {}, onOpenAddress = {},
            )
        }
    }

    @Test
    fun newTabArabic() = render(false) { NewTabPage(onSearch = {}, onOpen = {}, frequent = sites) }

    @Test
    fun newTabArabicDark() = render(true) { NewTabPage(onSearch = {}, onOpen = {}, frequent = sites) }
}
