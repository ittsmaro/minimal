package maro.minimal

import maro.minimal.browser.Blocklist
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * Loads the real shipped list and runs the real matcher over it. A blocker cannot pass
 * this by compiling: either the domains are found or they are not.
 */
class BlocklistAssetTest {

    private fun load() {
        val asset = File("src/main/assets/block.domains")
        assertTrue("asset missing at ${asset.absolutePath}", asset.exists())
        GZIPInputStream(asset.inputStream()).use { Blocklist.loadFrom(it) }
    }

    @Test
    fun shippedListLoads() {
        load()
        assertTrue("only ${Blocklist.size} domains loaded", Blocklist.size > 100_000)
    }

    @Test
    fun knownAdHostsAreBlocked() {
        load()
        assertTrue("googlesyndication.com", Blocklist.isBlocked("googlesyndication.com"))
        assertTrue("pagead2.googlesyndication.com", Blocklist.isBlocked("pagead2.googlesyndication.com"))
        assertTrue("x.y.googlesyndication.com", Blocklist.isBlocked("x.y.googlesyndication.com"))
    }

    @Test
    fun ordinarySitesAreNotBlocked() {
        load()
        assertFalse("github.com", Blocklist.isBlocked("github.com"))
        assertFalse("wikipedia.org", Blocklist.isBlocked("wikipedia.org"))
        assertFalse("net", Blocklist.isBlocked("net"))
    }

    @Test
    fun selfCheckPasses() {
        load()
        assertTrue(Blocklist.diagnosticsText(), Blocklist.selfCheckPassed)
    }
}
