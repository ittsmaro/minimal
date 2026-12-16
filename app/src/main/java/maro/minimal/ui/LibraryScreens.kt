package maro.minimal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import maro.minimal.R
import maro.minimal.browser.Bookmark
import maro.minimal.browser.HistoryEntry
import maro.minimal.browser.SearchEngine
import maro.minimal.browser.Store
import maro.minimal.browser.ThemeChoice
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T

/** The header every second screen shares, so they all read as the same app. */
@Composable
private fun ScreenHeader(title: String, action: String?, onAction: (() -> Unit)?, onDone: () -> Unit) {
    val colors = LocalMinimalColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 20.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = T.header, color = colors.text)
        Spacer(Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(
                text = action,
                style = T.meta,
                color = colors.clay,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onAction() }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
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
}

@Composable
private fun SearchField(value: String, hint: String, onChange: (String) -> Unit) {
    val colors = LocalMinimalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.field)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = T.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.clay),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (value.isEmpty()) {
                    Text(hint, style = T.body, color = colors.textMuted, maxLines = 1)
                }
                inner()
            },
        )
    }
}

@Composable
fun HistoryScreen(
    entries: List<HistoryEntry>,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenHeader(stringResource(R.string.history), stringResource(R.string.clear_all), onClear, onDone)
        SearchField(query, stringResource(R.string.search_history), onQuery)
        if (entries.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.nothing_here), style = T.meta, color = colors.textMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(entries, key = { it.url }) { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .clickable { onOpen(entry.url) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, style = T.action, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                maro.minimal.browser.Urls.display(entry.url),
                                style = T.meta,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(50)).clickable { onDelete(entry.url) },
                            contentAlignment = Alignment.Center,
                        ) {
                            CloseGlyph(Modifier.size(9.dp), colors.textMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BookmarksScreen(
    items: List<Bookmark>,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenHeader(stringResource(R.string.bookmarks), stringResource(R.string.clear_all), onClear, onDone)
        SearchField(query, stringResource(R.string.search_bookmarks), onQuery)
        if (items.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.nothing_here), style = T.meta, color = colors.textMuted)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(items, key = { it.url }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .clickable { onOpen(item.url) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(item.title, style = T.action, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                maro.minimal.browser.Urls.display(item.url),
                                style = T.meta,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(50)).clickable { onDelete(item.url) },
                            contentAlignment = Alignment.Center,
                        ) {
                            CloseGlyph(Modifier.size(9.dp), colors.textMuted)
                        }
                    }
                }
            }
        }
    }
}

/** Settings, built from this app's own type scale and colors rather than a preferences list. */
@Composable
fun SettingsScreen(
    onDone: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var homepage by remember { mutableStateOf(Store.homepage) }
    Column(Modifier.fillMaxSize().background(colors.page)) {
        ScreenHeader(stringResource(R.string.settings), null, null, onDone)
        LazyColumn(
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                SectionLabel(stringResource(R.string.search_engine))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchEngine.entries.forEach { engine ->
                        ChoiceChip(engine.title, Store.searchEngine == engine) {
                            maro.minimal.browser.Store.setSearchEngine(context, engine)
                        }
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.homepage))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(colors.field)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = homepage,
                        onValueChange = { homepage = it },
                        singleLine = true,
                        textStyle = T.body.copy(color = colors.text),
                        cursorBrush = SolidColor(colors.clay),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (homepage.isEmpty()) {
                                Text(stringResource(R.string.homepage_hint), style = T.body, color = colors.textMuted, maxLines = 1)
                            }
                            inner()
                        },
                    )
                    if (homepage != Store.homepage) {
                        Text(
                            text = stringResource(R.string.save),
                            style = T.meta,
                            color = colors.clay,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    maro.minimal.browser.Store.setHomepage(context, homepage)
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.data_saver))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.on), Store.dataSaver) {
                        Store.setDataSaver(context, true)
                    }
                    ChoiceChip(stringResource(R.string.off), !Store.dataSaver) {
                        Store.setDataSaver(context, false)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.data_saver_hint), style = T.meta, color = colors.textMuted)
            }
            item {
                SectionLabel(stringResource(R.string.app_lock))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.on), Store.lockEnabled) {
                        Store.setLock(context, true)
                    }
                    ChoiceChip(stringResource(R.string.off), !Store.lockEnabled) {
                        Store.setLock(context, false)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.app_lock_hint), style = T.meta, color = colors.textMuted)
            }
            item {
                SectionLabel(stringResource(R.string.wipe_on_exit))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChoiceChip(stringResource(R.string.on), Store.wipeOnExit) {
                        Store.setWipeOnExit(context, true)
                    }
                    ChoiceChip(stringResource(R.string.off), !Store.wipeOnExit) {
                        Store.setWipeOnExit(context, false)
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.wipe_on_exit_hint), style = T.meta, color = colors.textMuted)
            }
            item {
                var confirming by remember { mutableStateOf(false) }
                Text(
                    text = stringResource(R.string.clear_data),
                    style = T.action,
                    color = colors.clay,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(colors.field)
                        .clickable { confirming = true }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                )
                if (confirming) {
                    AlertDialog(
                        onDismissRequest = { confirming = false },
                        title = { Text(stringResource(R.string.clear_data), style = T.action, color = colors.text) },
                        text = { Text(stringResource(R.string.clear_data_question), style = T.meta, color = colors.textMuted) },
                        confirmButton = {
                            Text(
                                text = stringResource(R.string.clear_all),
                                style = T.action,
                                color = colors.clay,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        Store.clearEverything(context)
                                        runCatching {
                                            android.webkit.CookieManager.getInstance().removeAllCookies(null)
                                            android.webkit.WebStorage.getInstance().deleteAllData()
                                        }
                                        confirming = false
                                    }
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
                                    .clickable { confirming = false }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        },
                        containerColor = colors.surface,
                    )
                }
            }
            item {
                SectionLabel(stringResource(R.string.theme))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChoice.entries.forEach { choice ->
                        ChoiceChip(
                            when (choice) {
                                ThemeChoice.System -> stringResource(R.string.theme_system)
                                ThemeChoice.Light -> stringResource(R.string.theme_light)
                                ThemeChoice.Dark -> stringResource(R.string.theme_dark)
                            },
                            Store.theme == choice,
                        ) {
                            maro.minimal.browser.Store.setTheme(context, choice)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    val colors = LocalMinimalColors.current
    Text(text, style = T.meta, color = colors.textMuted)
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalMinimalColors.current
    Text(
        text = label,
        style = T.meta,
        color = if (selected) colors.text else colors.textMuted,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) colors.claySoft else colors.field)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
    )
}

/** Find in page, in the bar area rather than on its own screen. */
@Composable
fun FindBar(
    query: String,
    count: Int,
    onQuery: (String) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.field)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            singleLine = true,
            textStyle = T.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.clay),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                if (query.isEmpty()) Text(stringResource(R.string.find_in_page), style = T.body, color = colors.textMuted, maxLines = 1)
                inner()
            },
        )
        Text(Fmt.number(count), style = T.meta, color = colors.textMuted)
        Spacer(Modifier.width(6.dp))
        Text("↑", style = T.action, color = colors.text, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onPrevious() }.padding(horizontal = 8.dp, vertical = 4.dp))
        Text("↓", style = T.action, color = colors.text, modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onNext() }.padding(horizontal = 8.dp, vertical = 4.dp))
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(50)).clickable { onClose() }, contentAlignment = Alignment.Center) {
            CloseGlyph(Modifier.size(9.dp), colors.textMuted)
        }
    }
}
