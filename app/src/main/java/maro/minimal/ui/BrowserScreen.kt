package maro.minimal.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import maro.minimal.R
import maro.minimal.browser.BrowserTab
import maro.minimal.browser.BrowserViewModel
import maro.minimal.browser.BrowserViewModel.Mode
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.Motion
import maro.minimal.ui.theme.T

@Composable
fun BrowserScreen(vm: BrowserViewModel) {
    val colors = LocalMinimalColors.current
    val active = vm.active
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    // Captured once: the page keeps its full height while the keyboard resizes the window,
    // so the page never gets squashed frame by frame as the IME comes up.
    val configuration = LocalConfiguration.current
    val pageHeight = remember { configuration.screenHeightDp.dp }

    val expand = remember { Animatable(0f) }
    LaunchedEffect(vm.mode) {
        expand.animateTo(
            targetValue = if (vm.mode == Mode.Address) 1f else 0f,
            animationSpec = Motion.surface(),
        )
    }

    LaunchedEffect(vm.mode) {
        if (vm.mode == Mode.Address) {
            // Focus and keyboard are requested from inside the bar, once its field is
            // attached. Asking here raced the composition and threw.
            runCatching { keyboard?.show() }
        } else {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }

    LaunchedEffect(active?.id, active?.url, active?.title) {
        val tab = active ?: return@LaunchedEffect
        if (!tab.isNewTab && tab.url.isNotBlank()) vm.rememberVisit(tab.title, tab.url)
    }

    // The blocker counts from a background thread; mirror it while a page is loading.
    LaunchedEffect(active?.id, active?.loading) {
        val tab = active ?: return@LaunchedEffect
        while (tab.loading) {
            tab.blocked = tab.blockedCounter.get()
            delay(200)
        }
        tab.blocked = tab.blockedCounter.get()
    }

    // One place decides what back means. When nothing here can consume it the handler is
    // off, so the system leaves the app from the first page and only from there.
    val canGoBack = active?.canGoBack == true
    val consumesBack = vm.mode != Mode.Browsing || canGoBack
    BackHandler(enabled = consumesBack) {
        when {
            vm.mode == Mode.Address -> vm.closeAddress()
            vm.mode == Mode.Tabs -> vm.closeTabs()
            canGoBack -> active?.goBack()
        }
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {

        // page
        Box(
            Modifier
                .fillMaxWidth()
                .requiredHeight(pageHeight)
                .graphicsLayer {
                    val s = 1f - 0.055f * expand.value
                    scaleX = s
                    scaleY = s
                    transformOrigin = TransformOrigin(0.5f, 0.42f)
                },
        ) {
            if (active != null) {
                if (active.isNewTab) {
                    NewTabPage(
                        onSearch = { vm.openAddress() },
                        onOpen = { vm.openInActive(it) },
                        frequent = vm.frequent(),
                    )
                } else {
                    WebHost(active)
                }
            }
        }

        // dim behind the expanded bar
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.18f * expand.value)))

        // page progress
        if (active != null && active.loading) {
            val progress by animateFloatAsState(
                targetValue = active.progress.coerceIn(0f, 1f),
                animationSpec = Motion.snappy(),
                label = "progress",
            )
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth(progress)
                    .height(2.dp)
                    .background(colors.clay),
            )
        }

        // tab grid
        AnimatedVisibility(
            visible = vm.mode == Mode.Tabs,
            enter = fadeIn(Motion.surface()) +
                scaleIn(
                    initialScale = 0.985f,
                    animationSpec = Motion.entrance(),
                ),
            exit = fadeOut(Motion.exit()) +
                scaleOut(
                    targetScale = 0.99f,
                    animationSpec = Motion.exit(),
                ),
        ) {
            TabGrid(
                tabs = vm.tabs,
                activeId = vm.activeId,
                onSelect = { vm.selectTab(it) },
                onClose = { vm.closeTab(it) },
                onNewTab = { vm.newTab() },
                onDone = { vm.closeTabs() },
            )
        }

        // the pill / address bar
        AnimatedVisibility(
            visible = vm.mode != Mode.Tabs,
            enter = fadeIn(Motion.entrance()),
            exit = fadeOut(Motion.exit()),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.fillMaxWidth()) {
                BrowserBar(
                    expand = expand.value,
                    title = active?.title?.takeIf { it.isNotBlank() }
                        ?: active?.url?.let { maro.minimal.browser.Urls.display(it) }
                        ?: stringResource(R.string.new_tab),
                    tabCount = vm.tabs.size,
                    blockedCount = active?.blocked ?: 0,
                    canGoBack = canGoBack,
                    address = vm.address,
                    addressVisible = vm.mode == Mode.Address,
                    focusRequester = focusRequester,
                    onAddressChange = vm::updateAddress,
                    onSubmit = { vm.submitAddress() },
                    onCancel = { vm.closeAddress() },
                    onClear = { vm.updateAddress("") },
                    onBack = { active?.goBack() },
                    onOpenAddress = { vm.openAddress() },
                )
                if (expand.value > 0.02f) {
                    val suggestions = vm.recents.take(3)
                    if (suggestions.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 26.dp, vertical = 6.dp)
                                .alpha(expand.value),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            suggestions.forEachIndexed { i, recent ->
                                if (i > 0) {
                                    Text("·", style = T.meta, color = colors.textMuted)
                                }
                                Text(
                                    text = recent.title,
                                    style = T.meta,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .weight(1f, fill = false)
                                        .clickable { vm.openInActive(recent.url) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WebHost(tab: BrowserTab) {
    val context = LocalContext.current
    val host = remember { FrameLayout(context) }

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { host },
    )

    LaunchedEffect(tab.id) {
        val webView = tab.webView
        if (webView.parent !== host) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            host.removeAllViews()
            host.addView(
                webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
    }
}
