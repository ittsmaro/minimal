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
        assertTrue("paths asset missing", paths.exists())
        assertTrue("cosmetic asset missing", cosmetic.exists())
        GZIPInputStream(paths.inputStream()).use { p ->
            GZIPInputStream(cosmetic.inputStream()).use { c -> Filters.loadFrom(p, c) }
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
    fun cosmeticScriptIsInjectable() {
        load()
        val script = Filters.cosmeticScript()
        assertTrue("script empty", script.length > 10_000)
        assertTrue("not wrapped", script.startsWith("(function()"))
    }
}
