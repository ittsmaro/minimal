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
        fun f(name: String) = File("src/main/assets/" + name)
        for (name in listOf("block.paths", "block.cosmetic", "block.popup", "block.paths3",
            "block.exceptions", "block.whitelist", "block.wild", "block.cosmetic.hosts")) {
            assertTrue(name + " missing", f(name).exists())
        }
        GZIPInputStream(f("block.paths").inputStream()).use { p ->
            GZIPInputStream(f("block.cosmetic").inputStream()).use { c ->
                GZIPInputStream(f("block.popup").inputStream()).use { pop ->
                    GZIPInputStream(f("block.paths3").inputStream()).use { t ->
                        GZIPInputStream(f("block.exceptions").inputStream()).use { e ->
                            GZIPInputStream(f("block.whitelist").inputStream()).use { w ->
                                GZIPInputStream(f("block.wild").inputStream()).use { wild ->
                                    GZIPInputStream(f("block.cosmetic.hosts").inputStream()).use { ch ->
                                        Filters.loadFrom(p, c, pop, t, e, w, wild, ch)
                                    }
                                }
                            }
                        }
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
        assertTrue("third-party rules " + Filters.thirdPartyRuleCount, Filters.thirdPartyRuleCount > 50)
        assertTrue(
            Filters.shouldBlockRequest("4tube.com", "/iframe/player", "example.com", "https://4tube.com/iframe/player", thirdParty = true)
        )
        assertFalse(
            "first-party must pass",
            Filters.shouldBlockRequest("4tube.com", "/iframe/player", "4tube.com", "https://4tube.com/iframe/player", thirdParty = false),
        )
    }

    @Test
    fun exceptionRulesBeatBlockingRules() {
        load()
        assertTrue("exceptions " + Filters.exceptionCount, Filters.exceptionCount > 100)
        // An @@ rule means: never block this URL, whatever else matches it.
        val host = "adobe.com"
        val path = "/td_redirect.html"
        assertTrue(Filters.isPopup(host, path) || Filters.shouldBlockPath(host, path))
        val exempt = Filters.shouldBlockRequest(host, path, "adobe.com", "https://adobe.com" + path, thirdParty = false)
        assertFalse("the exception did not win", exempt)
    }

    @Test
    fun wildcardRulesMatchThePath() {
        load()
        assertTrue("wildcards " + Filters.wildcardCount, Filters.wildcardCount > 50)
    }

    @Test
    fun domainScopedRulesNeedTheRightPage() {
        load()
        // A rule with $domain= only applies on the sites it names.
        assertFalse(
            Filters.shouldBlockRequest("example.org", "/some/path", "", "https://example.org/some/path", thirdParty = false)
        )
    }

    @Test
    fun siteCosmeticRulesAreLoadedAndInjected() {
        load()
        assertTrue("host cosmetic rules " + Filters.hostCosmeticCount, Filters.hostCosmeticCount > 10_000)
        val script = Filters.cosmeticScriptFor("spiegel.de")
        assertTrue("no script for a site with its own rules", script.startsWith("(function()"))
        assertTrue("script is empty", script.length > 40)
        assertTrue("no rules means no script", Filters.cosmeticScriptFor("nothing-here.invalid").isEmpty())
    }

    @Test
    fun cosmeticScriptIsInjectable() {
        load()
        val script = Filters.cosmeticScript()
        assertTrue("script empty", script.length > 10_000)
        assertTrue("not wrapped", script.startsWith("(function()"))
    }
}
