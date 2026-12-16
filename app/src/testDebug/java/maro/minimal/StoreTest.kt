package maro.minimal

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import maro.minimal.browser.SearchEngine
import maro.minimal.browser.Store
import maro.minimal.browser.ThemeChoice
import maro.minimal.browser.Urls
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** History, bookmarks and the settings that actually change behaviour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class StoreTest {

    private val app: Application get() = ApplicationProvider.getApplicationContext()

    @Before
    fun setUp() {
        Store.init(app)
        Store.clearHistory(app)
        Store.clearBookmarks(app)
    }

    @Test
    fun historyKeepsTheNewestFirstAndSearches() {
        Store.addHistory(app, "https://mada.net/one", "One")
        Store.addHistory(app, "https://example.com/two", "Two")
        assertEquals("https://example.com/two", Store.history.first().url)
        assertEquals(1, Store.searchHistory("mada").size)
        assertEquals(2, Store.searchHistory("").size)
        Store.removeHistory(app, "https://example.com/two")
        assertEquals(1, Store.history.size)
        assertTrue(File(app.filesDir, "store/history.json").exists())
    }

    @Test
    fun theSameUrlIsNotRepeatedInHistory() {
        Store.addHistory(app, "https://mada.net/one", "One")
        Store.addHistory(app, "https://mada.net/one", "One again")
        assertEquals(1, Store.history.size)
        assertEquals("One again", Store.history.first().title)
    }

    @Test
    fun bookmarkTogglesBothWays() {
        assertFalse(Store.isBookmarked("https://mada.net"))
        assertTrue(Store.toggleBookmark(app, "https://mada.net", "Mada"))
        assertTrue(Store.isBookmarked("https://mada.net"))
        assertTrue(File(app.filesDir, "store/bookmarks.json").exists())
        assertFalse(Store.toggleBookmark(app, "https://mada.net", "Mada"))
        assertFalse(Store.isBookmarked("https://mada.net"))
    }

    @Test
    fun theSearchEngineSettingChangesWhatTypingSearches() {
        Store.setSearchEngine(app, SearchEngine.Bing)
        assertTrue(Urls.normalize("hello world").startsWith("https://www.bing.com/search?q="))
        Store.setSearchEngine(app, SearchEngine.DuckDuckGo)
        assertTrue(Urls.normalize("hello world").startsWith("https://duckduckgo.com/?q="))
        assertTrue(Urls.normalize("mada.net").startsWith("https://mada.net"))
    }

    @Test
    fun theThemeSettingIsRemembered() {
        Store.setTheme(app, ThemeChoice.Dark)
        assertEquals(ThemeChoice.Dark, Store.theme)
        assertTrue(File(app.filesDir, "store/settings.json").readText().contains("Dark"))
    }
}
