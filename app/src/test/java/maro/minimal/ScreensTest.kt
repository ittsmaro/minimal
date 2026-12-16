package maro.minimal

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import app.cash.paparazzi.Paparazzi
import android.graphics.Bitmap
import maro.minimal.browser.TabLike
import maro.minimal.ui.BrowserBar
import maro.minimal.ui.TabGrid
import maro.minimal.ui.NewTabPage
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.MinimalTheme
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * Renders the chrome on the JVM so it can actually be looked at: 390x844, light and dark,
 * Arabic and English. WebView content cannot render here, so these snapshots cover the
 * chrome only.
 */
class ScreensTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1024, screenHeight = 2216, density = Density.XXHIGH, softButtons = false),
        theme = "android:Theme.Material.NoActionBar",
    )

    private val sites = listOf(
        "مدى" to "https://mada.net",
        "الجزيرة" to "https://www.aljazeera.net",
        "ويكيبيديا" to "https://ar.wikipedia.org",
        "يوتيوب" to "https://m.youtube.com",
        "بريد" to "https://mail.google.com",
    )

    private fun render(rtl: Boolean, dark: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
        paparazzi.snapshot {
            CompositionLocalProvider(LocalLayoutDirection provides if (rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                MinimalTheme(dark = dark) {
                    Box(Modifier.fillMaxSize().background(LocalMinimalColors.current.page)) {
                        content()
                    }
                }
            }
        }
    }

    private fun pill(expanded: Boolean, rtl: Boolean, dark: Boolean, name: String) {
        Locale.setDefault(if (rtl) Locale("ar", "EG") else Locale.ENGLISH)
        render(rtl, dark) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                BrowserBar(
                    expand = if (expanded) 1f else 0f,
                    title = "المدينة اللي تعلّمت أن تصمت",
                    tabCount = 4,
                    blockedCount = 14,
                    canGoBack = true,
                    address = if (expanded) "mada.net/مقالات" else "",
                    addressVisible = expanded,
                    focusRequester = FocusRequester(),
                    onAddressChange = {},
                    onSubmit = {},
                    onCancel = {},
                    onClear = {},
                    onBack = {},
                    onOpenAddress = {},
                )
            }
        }
        println("snapshot: $name")
    }

    @Test
    fun pillArabicLight() = pill(expanded = false, rtl = true, dark = false, name = "pill-ar-light")

    @Test
    fun pillArabicExpanded() = pill(expanded = true, rtl = true, dark = false, name = "bar-ar-expanded")

    @Test
    fun pillEnglishLight() = pill(expanded = false, rtl = false, dark = false, name = "pill-en-light")

    @Test
    fun pillArabicDark() = pill(expanded = false, rtl = true, dark = true, name = "pill-ar-dark")

    private class FakeTab(
        override val id: String,
        override val title: String,
        override val url: String,
    ) : TabLike {
        override val snapshot: Bitmap? = null
    }

    private fun grid(rtl: Boolean, dark: Boolean) {
        Locale.setDefault(if (rtl) Locale("ar", "EG") else Locale.ENGLISH)
        val tabs = listOf(
            FakeTab("1", if (rtl) "المدينة اللي تعلّمت أن تصمت" else "The city that learned to be quiet", "https://mada.net/article"),
            FakeTab("2", if (rtl) "ثقافة — الجزيرة" else "Culture - Al Jazeera", "https://aljazeera.net/culture"),
            FakeTab("3", if (rtl) "القاهرة — ويكيبيديا" else "Cairo - Wikipedia", "https://ar.wikipedia.org/wiki/Cairo"),
            FakeTab("4", if (rtl) "وسط البلد — خرائط" else "Downtown - Maps", "https://maps.google.com"),
        )
        render(rtl, dark) {
            TabGrid(
                tabs = tabs,
                activeId = "1",
                onSelect = {},
                onClose = {},
                onNewTab = {},
                onDone = {},
                showImmediately = true,
            )
        }
    }

    @Test
    fun tabGridArabic() = grid(rtl = true, dark = false)

    @Test
    fun tabGridEnglishDark() = grid(rtl = false, dark = true)

    @Test
    fun newTabArabic() {
        Locale.setDefault(Locale("ar", "EG"))
        render(rtl = true, dark = false) {
            NewTabPage(onSearch = {}, onOpen = {}, frequent = sites)
        }
    }

    @Test
    fun newTabEnglishDark() {
        Locale.setDefault(Locale.ENGLISH)
        render(rtl = false, dark = true) {
            NewTabPage(onSearch = {}, onOpen = {}, frequent = sites)
        }
    }
}
