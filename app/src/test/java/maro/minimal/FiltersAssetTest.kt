package maro.minimal

import maro.minimal.browser.Filters
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/** The real EasyList subset, loaded and exercised the way the app does it. */
class FiltersAssetTest {

    private fun load() {
        val paths = File("src/main/assets/block.paths")
        val cosmetic = File("src/main/assets/block.cosmetic")
        val popup = File("src/main/assets/block.popup")
        val third = File("src/main/assets/block.paths3")
        assertTrue("paths asset missing", paths.exists())
        assertTrue("cosmetic asset missing", cosmetic.exists())
        assertTrue("popup asset missing", popup.exists())
        assertTrue("third-party asset missing", third.exists())
        GZIPInputStream(paths.inputStream()).use { p ->
            GZIPInputStream(cosmetic.inputStream()).use { c ->
                GZIPInputStream(popup.inputStream()).use { pop ->
                    GZIPInputStream(third.inputStream()).use { t ->
                        Filters.loadFrom(p, c, pop, t)
                    }
                }
            }
        }
    }

    @Test
    fun loadsRuleCounts() {
        load()
        assertTrue("path rules ${Filters.pathRuleCount}", Filters.pathRuleCount > 1_000)
        assertTrue("selectors ${Filters.selectorCount}", Filters.selectorCount > 1_000)
    }

    @Test
    fun unrelatedHostIsNotBlockedByPathRules() {
        load()
        assertFalse(Filters.shouldBlockPath("github.com", "/pagead/js/adsbygoogle.js"))
        assertFalse(Filters.shouldBlockPath("wikipedia.org", "/ads/banner.js"))
    }

    @Test
    fun popupRulesAreLoadedAndMatch() {
        load()
        assertTrue("popup rules " + Filters.popupRuleCount, Filters.popupRuleCount > 1_000)
        assertTrue(Filters.isPopup("11x11.com", "/"))
        assertTrue("parent domain", Filters.isPopup("cdn.11x11.com", "/x.js"))
        assertTrue(Filters.isPopup("americascardroom.eu", "/ads/banner.png"))
        assertFalse(Filters.isPopup("github.com", "/"))
    }

    @Test
    fun thirdPartyRulesOnlyApplyToOtherSites() {
        load()
        assertTrue("third-party rules " + Filters.thirdPartyRuleCount, Filters.thirdPartyRuleCount > 500)
        assertTrue(Filters.shouldBlockPath("152media.com", "/ad.js", thirdParty = true))
        assertFalse("first-party must pass", Filters.shouldBlockPath("152media.com", "/ad.js", thirdParty = false))
        assertTrue("parent domain", Filters.shouldBlockPath("edge.workers.dev", "/init/x", thirdParty = true))
    }

    @Test
    fun cosmeticScriptIsInjectable() {
        load()
        val script = Filters.cosmeticScript()
        assertTrue("script empty", script.length > 10_000)
        assertTrue("not wrapped", script.startsWith("(function()"))
    }
}
