package maro.minimal.ui

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import maro.minimal.browser.FileChooser
import maro.minimal.browser.Reader
import maro.minimal.browser.Store
import maro.minimal.browser.WebPermissions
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
    var historyQuery by remember { mutableStateOf("") }
    var bookmarksQuery by remember { mutableStateOf("") }

    // A page's file input, answered exactly once: the picked files, or null on cancel.
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uris = if (result.resultCode == Activity.RESULT_OK) {
            FileChooser.extract(result.data)
        } else {
            emptyList()
        }
        FileChooser.deliver(uris)
    }
    LaunchedEffect(Unit) {
        FileChooser.requests.collect { request ->
            runCatching { filePicker.launch(FileChooser.intentFor(request)) }
                .onFailure { FileChooser.deliver(emptyList()) }
        }
    }

    // A page asking for camera, microphone or location: Android asks him first.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { granted -> WebPermissions.deliver(granted) }
    LaunchedEffect(Unit) {
        WebPermissions.asks.collect { ask -> permissionLauncher.launch(ask.android) }
    }

    // Where downloads go. The system picker opens on Downloads by default.
    val folderPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri -> vm.chooseFolder(uri) }

    // Captured once: the page keeps its full height while the keyboard resizes the window,
    // so the page never gets squashed frame by frame as the IME comes up.
    val configuration = LocalConfiguration.current
    val pageHeight = remember { configuration.screenHeightDp.dp }
    val wide = configuration.screenWidthDp >= 600

    val expand = remember { Animatable(0f) }
    LaunchedEffect(vm.mode) {
        expand.animateTo(
            targetValue = if (vm.mode == Mode.Address) 1f else 0f,
            animationSpec = Motion.morph(),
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
    LaunchedEffect(active?.id) {
        val tab = active ?: return@LaunchedEffect
        while (true) {
            val count = tab.blockedCounter.get()
            if (count != tab.blocked) tab.blocked = count
            delay(400)
        }
    }

    // One place decides what back means, and it asks the live WebView rather than a
    // mirrored flag: a stale mirror is how a browser ends up closing the app on a page
    // that still has history.
    val activity = LocalContext.current.findActivity()
    BackHandler(enabled = active != null) {
        when {
            vm.mode == Mode.Address -> vm.closeAddress()
            vm.mode == Mode.Tabs -> vm.closeTabs()
            vm.mode == Mode.Downloads -> vm.closeDownloads()
            vm.mode == Mode.Reader -> vm.closeReader()
            vm.mode == Mode.History || vm.mode == Mode.Bookmarks || vm.mode == Mode.Settings ||
            vm.mode == Mode.Extensions ->
                vm.closeLibrary()
            vm.finding -> vm.closeFind()
            active?.webView?.canGoBack() == true -> active.webView.goBack()
            vm.goToPreviousTab() -> Unit
            else -> activity?.finish()
        }
    }
    val canGoBack = active?.canGoBack == true

    // He asked to download something: say what it is and how big before starting.
    vm.pendingDownload?.let { pending ->
        AlertDialog(
            onDismissRequest = { vm.cancelDownload() },
            title = {
                Text(stringResource(R.string.download_ask), style = T.action, color = colors.text)
            },
            text = {
                Text(
                    text = pending.name + if (pending.length > 0) "\n" + Fmt.bytes(pending.length) else "",
                    style = T.meta,
                    color = colors.textMuted,
                )
            },
            confirmButton = {
                Text(
                    text = stringResource(R.string.download),
                    style = T.action,
                    color = colors.clay,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { vm.confirmDownload() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            },
            dismissButton = {
                Text(
                    text = stringResource(R.string.cancel),
                    style = T.action,
                    color = colors.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { vm.cancelDownload() }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            },
            containerColor = colors.surface,
        )
    }

    // A video going fullscreen: the page hands us its own view, so it gets the whole window.
    val customView = active?.customView
    if (customView != null) {
        DisposableEffect(customView) {
            runCatching {
                val window = activity?.window
                if (window != null) {
                    val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                    controller.systemBarsBehavior =
                        androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose {
                runCatching {
                    val window = activity?.window
                    if (window != null) {
                        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
                            .show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx).also { host ->
                        (customView.parent as? ViewGroup)?.removeView(customView)
                        host.addView(
                            customView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            ),
                        )
                    }
                },
            )
        }
    }

    Box(Modifier.fillMaxSize().background(colors.page)) {

        // page
        Box(
            Modifier
                .fillMaxWidth()
                .requiredHeight(pageHeight)
                .padding(top = if (wide) 46.dp else 0.dp)
                .graphicsLayer {
                    // The clip shows the page almost still while the bar grows: no visible
                    // margin appears at the edges and the brightness barely moves, so the
                    // scale and dim are kept to that small step and ride the same curve.
                    val s = 1f - 0.012f * expand.value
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
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.07f * expand.value)))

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
            enter = fadeIn(tween(Motion.MORPH_MS)) +
                scaleIn(
                    initialScale = 0.985f,
                    animationSpec = tween(Motion.MORPH_MS),
                ),
            exit = fadeOut(tween(160)) +
                scaleOut(
                    targetScale = 0.99f,
                    animationSpec = tween(160),
                ),
        ) {
            TabGrid(
                tabs = vm.tabs,
                activeId = vm.activeId,
                onSelect = { vm.selectTab(it) },
                onClose = { vm.closeTab(it) },
                onNewTab = { vm.newTab() },
                onDone = { vm.closeTabs() },
                onDownloads = { vm.openDownloads() },
                onHistory = { vm.openHistory() },
                onBookmarks = { vm.openBookmarks() },
                onSettings = { vm.openSettings() },
                onExtensions = { vm.openExtensions(); vm.closeTabs() },
                onPrivateTab = { vm.newTab(private = true) },
                onShare = { vm.shareActive() },
                onDesktop = { vm.toggleDesktop() },
                onBookmark = { vm.toggleBookmark() },
                onFind = { vm.openFind(); vm.closeTabs() },
                onReader = { vm.openReader(); vm.closeTabs() },
                onDataSaverSite = { vm.toggleDataSaverForActiveSite() },
                bookmarked = vm.isBookmarked(),
            )
        }

        // Wide screens get a real tab strip instead of the pill's grid.
        if (wide && vm.mode != Mode.Tabs && vm.mode != Mode.Downloads &&
            vm.mode != Mode.History && vm.mode != Mode.Bookmarks && vm.mode != Mode.Settings &&
            vm.mode != Mode.Extensions
        ) {
            TabStrip(
                tabs = vm.tabs,
                activeId = vm.activeId,
                onSelect = { vm.selectTab(it) },
                onClose = { vm.closeTab(it) },
                onNewTab = { vm.newTab() },
            )
        }

        // downloads
        AnimatedVisibility(
            visible = vm.mode == Mode.Downloads,
            enter = fadeIn(tween(Motion.MORPH_MS)) +
                scaleIn(initialScale = 0.985f, animationSpec = tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.99f, animationSpec = tween(160)),
        ) {
            DownloadsScreen(
                items = vm.downloads,
                folderLabel = vm.downloadFolderLabel(),
                onChooseFolder = { folderPicker.launch(null) },
                onDone = { vm.closeDownloads() },
                onPause = { vm.pauseDownload(it) },
                onResume = { vm.resumeDownload(it) },
                onRetry = { vm.retryDownload(it) },
                onDelete = { id, file -> vm.removeDownload(id, file) },
                onCopyLink = { vm.copyDownloadLink(it) },
                onOpen = { vm.openDownload(it) },
            )
        }

        // history, bookmarks, settings
        AnimatedVisibility(
            visible = vm.mode == Mode.History,
            enter = fadeIn(tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)),
        ) {
            HistoryScreen(
                entries = Store.searchHistory(historyQuery),
                query = historyQuery,
                onQuery = { historyQuery = it },
                onOpen = { vm.openInActive(it); vm.closeLibrary() },
                onDelete = { vm.removeHistory(it) },
                onClear = { vm.clearHistory() },
                onDone = { vm.closeLibrary() },
            )
        }

        AnimatedVisibility(
            visible = vm.mode == Mode.Bookmarks,
            enter = fadeIn(tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)),
        ) {
            BookmarksScreen(
                items = Store.searchBookmarks(bookmarksQuery),
                query = bookmarksQuery,
                onQuery = { bookmarksQuery = it },
                onOpen = { vm.openInActive(it); vm.closeLibrary() },
                onDelete = { vm.removeBookmark(it) },
                onClear = { vm.clearBookmarks() },
                onDone = { vm.closeLibrary() },
            )
        }

        AnimatedVisibility(
            visible = vm.mode == Mode.Settings,
            enter = fadeIn(tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)),
        ) {
            SettingsScreen(onDone = { vm.closeLibrary() })
        }

        AnimatedVisibility(
            visible = vm.mode == Mode.Extensions,
            enter = fadeIn(tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)),
        ) {
            ExtensionsScreen(onDone = { vm.closeLibrary() })
        }

        // reader mode
        AnimatedVisibility(
            visible = vm.mode == Mode.Reader,
            enter = fadeIn(tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)),
        ) {
            ReaderScreen(
                title = vm.readerTitle,
                text = vm.readerText,
                onDone = { vm.closeReader() },
            )
        }

        // the pill / address bar
        AnimatedVisibility(
            visible = vm.mode == Mode.Browsing || vm.mode == Mode.Address,
            enter = fadeIn(tween(Motion.MORPH_MS)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(Modifier.fillMaxWidth()) {
                if (vm.finding) {
                    FindBar(
                        query = vm.findQuery,
                        count = active?.findCount ?: 0,
                        onQuery = { vm.updateFind(it) },
                        onNext = { vm.findNext(true) },
                        onPrevious = { vm.findNext(false) },
                        onClose = { vm.closeFind() },
                    )
                }
                BrowserBar(
                    expand = expand.value,
                    title = active?.title?.takeIf { it.isNotBlank() }
                        ?: active?.url?.let { maro.minimal.browser.Urls.display(it) }
                        ?: stringResource(R.string.new_tab),
                    tabCount = if (wide) 0 else vm.tabs.size,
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
