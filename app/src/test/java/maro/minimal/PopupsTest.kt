package maro.minimal

import maro.minimal.browser.Popups
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rule that decides whether a main-frame navigation is his tap or a hijack. The
 * expensive mistake is blocking a real link, so that case is tested first.
 */
class PopupsTest {

    private val now = 10_000_000L

    @Test
    fun aTapToAnotherSiteAlwaysGoesThrough() {
        assertFalse(
            Popups.shouldBlock("mada.net", "youtube.com", hasGesture = true, lastGestureAt = now, now = now, popupRule = false)
        )
    }

    @Test
    fun aScriptNavigationToAnotherSiteIsBlocked() {
        assertTrue(
            Popups.shouldBlock(
                "mada.net", "adnetwork.example", hasGesture = false,
                lastGestureAt = now - 60_000, now = now, popupRule = false,
            )
        )
    }

    @Test
    fun aRedirectRightAfterATapIsAllowed() {
        assertFalse(
            Popups.shouldBlock(
                "bit.ly", "example.com", hasGesture = false,
                lastGestureAt = now - 300, now = now, popupRule = false,
            )
        )
    }

    @Test
    fun theSameSiteIsNeverBlocked() {
        assertFalse(Popups.shouldBlock("mada.net", "www.mada.net", false, 0, now, false))
        assertTrue(Popups.sameSite("cdn.example.com", "example.com"))
        assertFalse(Popups.sameSite("example.com", "notexample.com"))
    }

    @Test
    fun aPopupRuleBlocksEvenWhenTapped() {
        assertTrue(Popups.shouldBlock("mada.net", "ads.example", true, now, now, popupRule = true))
    }

    @Test
    fun anUnknownHostIsNotBlocked() {
        assertFalse(Popups.shouldBlock("", "example.com", false, 0, now, false))
        assertFalse(Popups.shouldBlock("mada.net", "", false, 0, now, false))
    }
}
