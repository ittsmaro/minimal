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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import maro.minimal.R
import maro.minimal.downloads.Downloads
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T

/**
 * The downloads screen: one row per file, its own progress, and the three things you would
 * want on it — pause or resume, delete, open. Filters sit at the top and only hide rows;
 * a running download keeps running whatever filter is on.
 */
@Composable
fun DownloadsScreen(
    items: List<Downloads.Item>,
    folderLabel: String?,
    onChooseFolder: () -> Unit,
    onDone: () -> Unit,
    onPause: (String) -> Unit,
    onResume: (String) -> Unit,
    onRetry: (String) -> Unit,
    onDelete: (String, Boolean) -> Unit,
    onCopyLink: (Downloads.Item) -> Unit,
    onOpen: (Downloads.Item) -> Unit,
) {
    val colors = LocalMinimalColors.current
    var filter by remember { mutableStateOf(0) }
    var deleting by remember { mutableStateOf<Downloads.Item?>(null) }

    // Deleting from the list is two questions: forget the download, and does the file go too?
    deleting?.let { item ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(item.name, style = T.action, color = colors.text) },
            text = { Text(stringResource(R.string.delete_file_question), style = T.meta, color = colors.textMuted) },
            confirmButton = {
                Text(
                    text = stringResource(R.string.delete_file_too),
                    style = T.action,
                    color = colors.clay,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            onDelete(item.id, true)
                            deleting = null
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                )
            },
            dismissButton = {
                Row {
                    Text(
                        text = stringResource(R.string.keep_file),
                        style = T.action,
                        color = colors.text,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                onDelete(item.id, false)
                                deleting = null
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                    Text(
                        text = stringResource(R.string.cancel),
                        style = T.action,
                        color = colors.textMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { deleting = null }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            },
            containerColor = colors.surface,
        )
    }

    val labels = listOf(
        stringResource(R.string.filter_all),
        stringResource(R.string.filter_images),
        stringResource(R.string.filter_video),
        stringResource(R.string.filter_audio),
        stringResource(R.string.filter_docs),
        stringResource(R.string.filter_other),
    )
    val shown = items.filter { kindOf(it) == filter || filter == 0 }

    Column(Modifier.fillMaxSize().background(colors.page)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 24.dp, end = 14.dp, top = 20.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.downloads), style = T.header, color = colors.text)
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.downloads_folder) + "  " +
                    (folderLabel ?: stringResource(R.string.app_storage)),
                style = T.meta,
                color = colors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = stringResource(R.string.choose_folder),
                style = T.meta,
                color = colors.clay,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onChooseFolder() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            labels.forEachIndexed { index, label ->
                val selected = filter == index
                Text(
                    text = label,
                    style = T.meta,
                    color = if (selected) colors.text else colors.textMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) colors.claySoft else colors.field)
                        .clickable { filter = index }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.downloads_empty),
                    style = T.meta,
                    color = colors.textMuted,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 18.dp,
                    end = 18.dp,
                    top = 4.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { item ->
                    DownloadRow(
                        item = item,
                        onPause = { onPause(item.id) },
                        onResume = { onResume(item.id) },
                        onRetry = { onRetry(item.id) },
                        onDelete = { deleting = item },
                        onCopyLink = { onCopyLink(item) },
                        onOpen = { onOpen(item) },
                    )
                }
            }
        }
    }
}

private fun kindOf(item: Downloads.Item): Int = when {
    item.mime.startsWith("image/") -> 1
    item.mime.startsWith("video/") -> 2
    item.mime.startsWith("audio/") -> 3
    item.mime.contains("pdf") || item.mime.startsWith("text/") ||
        item.mime.contains("word") || item.mime.contains("sheet") ||
        item.mime.contains("presentation") -> 4
    else -> 5
}

@Composable
private fun DownloadRow(
    item: Downloads.Item,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onDelete: () -> Unit,
    onCopyLink: () -> Unit,
    onOpen: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    val running = item.status == Downloads.Status.Running
    val paused = item.status == Downloads.Status.Paused || item.status == Downloads.Status.Queued
    val done = item.status == Downloads.Status.Done
    val failed = item.status == Downloads.Status.Failed

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.surface)
            .clickable(enabled = done) { onOpen() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = item.name,
            style = T.action,
            color = colors.text,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        val meta = when {
            failed -> stringResource(R.string.status_failed) + " · " + (item.error ?: "")
            done -> sizeText(item)
            running -> stringResource(R.string.status_downloading) + " · " + sizeText(item)
            paused && item.done > 0 -> stringResource(R.string.status_paused) + " · " + sizeText(item)
            else -> stringResource(R.string.status_waiting)
        }
        Text(
            text = meta,
            style = T.meta,
            color = if (failed) colors.clay else colors.textMuted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (running || (paused && item.done > 0)) {
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(colors.hairline),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(item.fraction.coerceIn(0.01f, 1f))
                        .height(3.dp)
                        .background(colors.clay),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (done) {
                RowAction(stringResource(R.string.open), colors.clay, onOpen)
                Spacer(Modifier.width(6.dp))
            }
            if (running) RowAction(stringResource(R.string.pause), colors.textMuted, onPause)
            if (paused) RowAction(stringResource(R.string.resume), colors.text, onResume)
            if (failed) RowAction(stringResource(R.string.download_again), colors.text, onRetry)
            if (done) RowAction(stringResource(R.string.download_again), colors.textMuted, onRetry)
            RowAction(stringResource(R.string.copy_link), colors.textMuted, onCopyLink)
            Spacer(Modifier.weight(1f))
            RowAction(stringResource(R.string.delete), colors.textMuted, onDelete)
        }
    }
}

@Composable
private fun RowAction(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Text(
        text = text,
        style = T.meta,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

private fun sizeText(item: Downloads.Item): String {
    val done = Fmt.bytes(item.done)
    return if (item.total > 0) done + " / " + Fmt.bytes(item.total) else done
}
