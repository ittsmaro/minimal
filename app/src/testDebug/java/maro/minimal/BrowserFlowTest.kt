package maro.minimal

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import maro.minimal.browser.BrowserViewModel
import maro.minimal.ui.BrowserScreen
import maro.minimal.ui.theme.MinimalTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Behaviour that used to be checked by hand, starting with the one that shipped broken:
 * tapping the pill must expand the address bar without throwing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class BrowserFlowTest {

    @get:Rule
    val compose = createComposeRule()

    private fun launch(): BrowserViewModel {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = BrowserViewModel(app)
        compose.setContent { MinimalTheme { BrowserScreen(vm) } }
        return vm
    }

    @Test
    fun tappingThePillExpandsTheAddressBar() {
        val vm = launch()
        compose.onNodeWithTag("pill").assertIsDisplayed()
        compose.onNodeWithTag("pill").performClick()
        compose.waitForIdle()
        assert(vm.mode == BrowserViewModel.Mode.Address) { "mode was ${vm.mode}" }
        compose.onNodeWithTag("addressField").assertExists()
    }

    @Test
    fun backClosesTheAddressBarBeforeLeavingTheApp() {
        val vm = launch()
        compose.onNodeWithTag("pill").performClick()
        compose.waitForIdle()
        compose.runOnIdle { vm.closeAddress() }
        compose.waitForIdle()
        assert(vm.mode == BrowserViewModel.Mode.Browsing)
    }

    @Test
    fun newTabAndCloseTab() {
        val vm = launch()
        compose.runOnIdle {
            vm.newTab()
            vm.newTab()
        }
        compose.waitForIdle()
        assert(vm.tabs.size == 3) { "tabs were ${vm.tabs.size}" }
        compose.runOnIdle { vm.closeActiveTab() }
        compose.waitForIdle()
        assert(vm.tabs.size == 2) { "tabs were ${vm.tabs.size}" }
    }

    @Test
    fun blockedHostIsInterceptedAndNormalHostIsNot() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        // The 509k-domain asset cannot be read by Robolectric's AssetManager (the merged
        // assets dir is not exposed to the test), so this exercises the matcher itself:
        // exact host, parent-domain walk, and the rule that a bare TLD never matches.
        maro.minimal.browser.Blocklist.loadForTest(
            listOf("doubleclick.net", "adservice.google.com", "example.org")
        )
        assert(maro.minimal.browser.Blocklist.isBlocked("doubleclick.net"))
        assert(maro.minimal.browser.Blocklist.isBlocked("ads.doubleclick.net"))
        assert(maro.minimal.browser.Blocklist.isBlocked("x.y.adservice.google.com"))
        assert(!maro.minimal.browser.Blocklist.isBlocked("github.com"))
        assert(!maro.minimal.browser.Blocklist.isBlocked("notdoubleclick.net"))
        assert(!maro.minimal.browser.Blocklist.isBlocked("net"))
    }
}
