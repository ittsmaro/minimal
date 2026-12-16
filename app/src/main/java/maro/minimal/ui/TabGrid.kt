package maro.minimal.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import maro.minimal.browser.Blocklist
import maro.minimal.browser.Filters
import maro.minimal.crash.CrashLog
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import maro.minimal.R
import maro.minimal.browser.TabLike
import maro.minimal.browser.Urls
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.Motion
import maro.minimal.ui.theme.T

/**
 * The tab grid. Cards settle in sequence rather than all at once: each starts 80ms after
 * the one before it, on its own spring, rising 20dp and scaling from 0.962. Closing a card
 * (the X, or a swipe up) lets the rest reflow on their placement springs.
 */
@Composable
fun TabGrid(
    tabs: List<TabLike>,
    activeId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onNewTab: () -> Unit,
    onDone: () -> Unit,
    onDownloads: () -> Unit,
    onHistory: () -> Unit,
    onBookmarks: () -> Unit,
    onSettings: () -> Unit,
    onExtensions: () -> Unit,
    onPrivateTab: () -> Unit,
    onShare: () -> Unit,
    onDesktop: () -> Unit,
    onBookmark: () -> Unit,
    onFind: () -> Unit,
    onReader: () -> Unit,
    onDataSaverSite: () -> Unit,
    bookmarked: Boolean,
    /** Test seam: draw the cards at rest instead of waiting for the stagger. */
    showImmediately: Boolean = false,
) {
    val colors = LocalMinimalColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showCrash by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var crashAvailable by remember { mutableStateOf(CrashLog.has(context)) }
    var crashText by remember { mutableStateOf("") }

    if (showDiagnostics) {
        val text = buildString {
            appendLine(Blocklist.diagnosticsText())
            appendLine(Filters.diagnosticsText())
            if (CrashLog.has(context)) {
                appendLine()
                appendLine("--- last crash ---")
                appendLine(CrashLog.read(context))
            }
        }
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            title = { Text(stringResource(R.string.diagnostics_title), style = T.action, color = colors.text) },
            text = {
                Text(
                    text = text,
                    style = T.meta,
                    color = colors.text,
                    modifier = Modifier.height(300.dp).verticalScroll(rememberScrollState()),
                )
            },
            confirmButton = {
                Text(
                    text = stringResource(R.string.copy),
                    style = T.action,
                    color = colors.text,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            clipboard.setText(AnnotatedString(text))
                            showDiagnostics = false
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            },
            dismissButton = {
                Text(
                    text = stringResource(R.string.close),
                    style = T.action,
                    color = colors.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showDiagnostics = false }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            },
            containerColor = colors.surface,
        )
    }

    if (showCrash) {
        crashText = CrashLog.read(context)
        AlertDialog(
            onDismissRequest = { showCrash = false },
            title = { Text(stringResource(R.string.crash_title), style = T.action, color = colors.text) },
            text = {
                Column {
                    Text(
                        text = crashText,
                        style = T.meta,
                        color = colors.text,
                        modifier = Modifier.height(240.dp).verticalScroll(rememberScrollState()),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.crash_hint), style = T.meta, color = colors.textMuted)
                }
            },
            confirmButton = {
                Text(
                    text = stringResource(R.string.copy),
                    style = T.action,
                    color = colors.text,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            clipboard.setText(AnnotatedString(crashText))
                            showCrash = false
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            },
            dismissButton = {
                Row {
                    Text(
                        text = stringResource(R.string.delete),
                        style = T.action,
                        color = colors.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                CrashLog.clear(context)
                                crashAvailable = false
                                showCrash = false
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                    Text(
                        text = stringResource(R.string.close),
                        style = T.action,
                        color = colors.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { showCrash = false }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            },
            containerColor = colors.surface,
        )
    }

    Column(Modifier.fillMaxSize().background(colors.grid)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 14.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.tabs) + " " + Fmt.number(tabs.size),
                style = T.header,
                color = colors.text,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.done),
                style = T.action,
                color = colors.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onDone() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.weight(1f),
        ) {
            itemsIndexed(tabs, key = { _, tab -> tab.id }) { index, tab ->
                TabCard(
                    tab = tab,
                    index = index,
                    showImmediately = showImmediately,
                    active = tab.id == activeId,
                    onSelect = { onSelect(tab.id) },
                    onClose = { onClose(tab.id) },
                    modifier = Modifier
                        .animateItem()
                        .height(236.dp),
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.downloads),
                style = T.meta,
                color = colors.textMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onDownloads() }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Text("·", style = T.meta, color = colors.textMuted)
            Text(
                text = stringResource(R.string.history),
                style = T.meta,
                color = colors.textMuted,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onHistory() }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.bookmarks),
                style = T.meta,
                color = colors.textMuted,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onBookmarks() }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.settings),
                style = T.meta,
                color = colors.textMuted,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onSettings() }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.extensions),
                style = T.meta,
                color = colors.textMuted,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onExtensions() }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            ActionText(stringResource(R.string.share)) { onShare() }
            ActionText(if (bookmarked) stringResource(R.string.bookmark_remove) else stringResource(R.string.bookmark_add)) { onBookmark() }
            ActionText(stringResource(R.string.desktop_site)) { onDesktop() }
            ActionText(stringResource(R.string.find_in_page)) { onFind() }
            ActionText(stringResource(R.string.reader)) { onReader() }
            if (maro.minimal.browser.Store.dataSaver) {
                ActionText(stringResource(R.string.data_saver_site)) { onDataSaverSite() }
            }
            Text("·", style = T.meta, color = colors.textMuted)
            val loaded = Blocklist.size > 0 && Blocklist.selfCheckPassed
            Text(
                text = if (loaded) {
                    stringResource(R.string.blocker_ok, Fmt.number(Blocklist.size))
                } else {
                    stringResource(R.string.blocker_failed)
                },
                style = T.meta,
                color = if (loaded) colors.textMuted else colors.clay,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { showDiagnostics = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }

        if (crashAvailable) {
            Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.crash_saved),
                    style = T.meta,
                    color = colors.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showCrash = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.claySoft)
                    .clickable { onNewTab() }
                    .padding(horizontal = 22.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlusGlyph(Modifier.size(14.dp), colors.text)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.new_tab), style = T.action, color = colors.text)
            }
        }
    }
}

@Composable
private fun TabCard(
    tab: TabLike,
    index: Int,
    showImmediately: Boolean = false,
    active: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalMinimalColors.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissDistance = with(density) { 110.dp.toPx() }
    val cardHeight = with(density) { 236.dp.toPx() }
    val rise = with(density) { 20.dp.toPx() }

    var shown by remember(tab.id) { mutableStateOf(showImmediately) }
    LaunchedEffect(tab.id) {
        if (showImmediately) return@LaunchedEffect
        delay(index * Motion.CARD_STAGGER_MS.toLong())
        shown = true
    }
    val appear by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = Motion.card(),
        label = "cardAppear",
    )
    val drag = remember { Animatable(0f) }

    Box(
        modifier
            .graphicsLayer {
                alpha = appear
                translationY = (1f - appear) * rise + drag.value
                val s = 0.962f + 0.038f * appear
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(12.dp))
            .background(colors.surface)
            .then(
                if (active) {
                    Modifier.border(1.dp, colors.clay.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                } else {
                    Modifier
                }
            )
            .clickable { onSelect() }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    scope.launch { drag.snapTo(drag.value + delta) }
                },
                onDragStopped = { velocity ->
                    if (drag.value < -dismissDistance || velocity < -1200f) {
                        scope.launch {
                            drag.animateTo(
                                targetValue = -cardHeight,
                                animationSpec = Motion.fly(),
                            )
                            onClose()
                        }
                    } else {
                        scope.launch {
                            drag.animateTo(
                                targetValue = 0f,
                                animationSpec = Motion.settle(),
                            )
                        }
                    }
                },
            ),
    ) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val snapshot: Bitmap? = tab.snapshot
                if (snapshot != null) {
                    Image(
                        bitmap = snapshot.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(Modifier.fillMaxSize().background(colors.field)) {
                        Text(
                            text = tab.title.ifBlank { Urls.display(tab.url) },
                            style = T.cardTitle,
                            color = colors.textMuted,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.Center).padding(18.dp),
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .clickable { onClose() },
                    contentAlignment = Alignment.Center,
                ) {
                    CloseGlyph(Modifier.size(10.dp), colors.textMuted)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = tab.title.ifBlank { Urls.display(tab.url) },
                    style = T.cardTitle,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
private fun ActionText(text: String, onClick: () -> Unit) {
    val colors = LocalMinimalColors.current
    Text(
        text = text,
        style = T.meta,
        color = colors.textMuted,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    )
}
