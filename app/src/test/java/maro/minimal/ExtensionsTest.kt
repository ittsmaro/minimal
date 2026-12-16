package maro.minimal

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import maro.minimal.browser.CustomRules
import maro.minimal.browser.Userscripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The two phase-10 engines: match patterns decide where a script runs, and both blocklist
 * syntaxes have to land in the same ruleset.
 */
@RunWith(RobolectricTestRunner::class)
class ExtensionsTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun reset() {
        Userscripts.init(context)
        CustomRules.init(context)
        CustomRules.clear(context)
    }

    @Test
    fun aWildcardSubdomainPatternCoversSubdomainsOnly() {
        assertTrue(Userscripts.matches("*://*.example.com/*", "https://a.example.com/page"))
        assertTrue(Userscripts.matches("*://*.example.com/*", "http://example.com/x"))
        assertFalse(Userscripts.matches("*://*.example.com/*", "https://example.org/page"))
        assertFalse(Userscripts.matches("*://*.example.com/*", "https://notexample.com/x"))
    }

    @Test
    fun anExactPatternDoesNotCoverOtherPaths() {
        assertTrue(Userscripts.matches("https://example.com/watch*", "https://example.com/watch?v=1"))
        assertFalse(Userscripts.matches("https://example.com/watch*", "https://example.com/feed"))
    }

    @Test
    fun theBlobOnlyCarriesScriptsForItsRunAt() {
        Userscripts.add(context, "start", "*://*.example.com/*", "document-start", "window.__a=1")
        Userscripts.add(context, "idle", "*://*.example.com/*", "document-idle", "window.__b=1")
        val start = Userscripts.blob("document-start")
        assertTrue(start.contains("window.__a=1"))
        assertFalse(start.contains("window.__b=1"))
        assertTrue(start.contains("location.href"))
        assertFalse(Userscripts.blob("document-idle").contains("window.__a=1"))
    }

    @Test
    fun aDisabledScriptStaysOutOfTheBlob() {
        Userscripts.add(context, "off", "*://*/*", "document-start", "window.__c=1")
        val id = Userscripts.all.last().id
        Userscripts.setEnabled(context, id, false)
        assertFalse(Userscripts.blob("document-start").contains("window.__c=1"))
    }

    @Test
    fun hostsAndAdblockLinesBothBecomeRules() {
        val added = CustomRules.addFromText(
            context,
            """
            ! a comment
            0.0.0.0 ads.example.com
            ||tracker.example.net^
            ||example.org/banner/*${'$'}image
            """.trimIndent(),
        )
        assertEquals(3, added)
        assertTrue(CustomRules.isBlocked("ads.example.com", "/"))
        assertTrue(CustomRules.isBlocked("deep.ads.example.com", "/x"))
        assertTrue(CustomRules.isBlocked("tracker.example.net", "/pixel"))
        assertTrue(CustomRules.isBlocked("example.org", "/banner/a.png"))
        assertFalse(CustomRules.isBlocked("example.org", "/article"))
        assertFalse(CustomRules.isBlocked("good.example.com", "/"))
    }

    @Test
    fun clearingEmptiesTheRuleset() {
        CustomRules.addFromText(context, "0.0.0.0 ads.example.com")
        CustomRules.clear(context)
        assertFalse(CustomRules.isBlocked("ads.example.com", "/"))
        assertEquals(0, CustomRules.domains.size)
    }
}
