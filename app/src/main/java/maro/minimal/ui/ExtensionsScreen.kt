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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import maro.minimal.R
import maro.minimal.browser.CustomRules
import maro.minimal.browser.Userscripts
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T

/** @name, @match / @include and @run-at out of a userscript header. */
private fun readMeta(code: String): Triple<String, String, String> {
    var name = ""
    var match = ""
    var runAt = "document-idle"
    for (raw in code.lineSequence()) {
        val line = raw.trim().removePrefix("//").trim().removePrefix("*").trim()
        if (!line.startsWith("@")) continue
        val key = line.substringBefore(' ').trim().lowercase()
        val value = line.substringAfter(' ', "").trim()
        when (key) {
            "@name" -> if (name.isEmpty()) name = value
            "@match", "@include" -> if (match.isEmpty()) match = value
            "@run-at" -> runAt = if (value.contains("start")) "document-start" else "document-idle"
        }
    }
    return Triple(name, match, runAt)
}

@Composable
private fun SectionLabel(text: String) {
    val colors = LocalMinimalColors.current
    Text(
        text = text,
        style = T.meta,
        color = colors.textMuted,
        modifier = Modifier.padding(start = 4.dp, top = 18.dp, bottom = 6.dp),
    )
}

@Composable
private fun Field(value: String, hint: String, onChange: (String) -> Unit, lines: Int = 1) {
    val colors = LocalMinimalColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.field)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = lines == 1,
            minLines = lines,
            maxLines = lines,
            textStyle = T.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.clay),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (value.isEmpty()) Text(hint, style = T.body, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                inner()
            },
        )
    }
}

@Composable
fun ExtensionsScreen(onDone: () -> Unit) {
    val colors = LocalMinimalColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showScript by remember { mutableStateOf(false) }
    var showPaste by remember { mutableStateOf(false) }
    var urlField by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun importFrom(text: String, label: String) {
        busy = true
        status = ""
        scope.launch {
            val added = withContext(Dispatchers.IO) { runCatching { CustomRules.addFromText(context, text) }.getOrDefault(-1) }
            status = if (added < 0) context.getString(R.string.ext_import_failed) else context.getString(R.string.ext_rules_added, label, added)
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().background(colors.page)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 14.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.extensions), style = T.header, color = colors.text)
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.ext_add_script),
                style = T.meta,
                color = colors.clay,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showScript = true }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
            Text(
                text = stringResource(R.string.done),
                style = T.action,
                color = colors.textMuted,
                modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onDone() }.padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { SectionLabel(stringResource(R.string.ext_userscripts)) }
            item {
                Text(
                    text = stringResource(R.string.ext_new_tabs_hint),
                    style = T.meta,
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            if (Userscripts.all.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.ext_no_scripts),
                        style = T.meta,
                        color = colors.textMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
            items(Userscripts.all, key = { it.id }) { script ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(script.name, style = T.body, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = script.match + "  ·  " + stringResource(
                                if (script.runAt == "document-start") R.string.ext_at_start else R.string.ext_at_idle
                            ),
                            style = T.meta.copy(textDirection = TextDirection.Ltr),
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = script.enabled,
                        onCheckedChange = { Userscripts.setEnabled(context, script.id, it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = colors.page,
                            checkedTrackColor = colors.clay,
                            uncheckedThumbColor = colors.textMuted,
                            uncheckedTrackColor = colors.field,
                            uncheckedBorderColor = colors.hairline,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.ext_delete),
                        style = T.meta,
                        color = colors.textMuted,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { Userscripts.remove(context, script.id) }.padding(horizontal = 8.dp, vertical = 8.dp),
                    )
                }
            }

            item { SectionLabel(stringResource(R.string.ext_custom_rules)) }
            item {
                Text(
                    text = stringResource(R.string.ext_rules_count, CustomRules.domains.size, CustomRules.paths.size),
                    style = T.meta.copy(textDirection = TextDirection.Ltr),
                    color = colors.textMuted,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        Field(urlField, stringResource(R.string.ext_import_hint), { urlField = it })
                    }
                    Text(
                        text = if (busy) "…" else stringResource(R.string.ext_import),
                        style = T.action,
                        color = if (urlField.isBlank() || busy) colors.textMuted else colors.clay,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(enabled = urlField.isNotBlank() && !busy) {
                                val url = urlField.trim()
                                urlField = ""
                                busy = true
                                status = ""
                                scope.launch {
                                    val text = withContext(Dispatchers.IO) { runCatching { CustomRules.fetch(url) }.getOrNull() }
                                    if (text == null) {
                                        status = context.getString(R.string.ext_import_failed)
                                        busy = false
                                    } else {
                                        val added = withContext(Dispatchers.IO) { runCatching { CustomRules.addFromText(context, text) }.getOrDefault(-1) }
                                        status = if (added < 0) context.getString(R.string.ext_import_failed) else context.getString(R.string.ext_rules_added, "", added)
                                        busy = false
                                    }
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                    )
                }
            }
            item {
                Text(
                    text = stringResource(R.string.ext_paste_list),
                    style = T.meta,
                    color = colors.clay,
                    modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showPaste = true }.padding(horizontal = 4.dp, vertical = 10.dp),
                )
            }
            if (status.isNotEmpty()) {
                item {
                    Text(status, style = T.meta, color = colors.textMuted, modifier = Modifier.padding(horizontal = 4.dp))
                }
            }
            if (CustomRules.domains.isNotEmpty() || CustomRules.paths.isNotEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.ext_clear_rules),
                        style = T.meta,
                        color = colors.textMuted,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { CustomRules.clear(context); status = "" }.padding(horizontal = 4.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }

    if (showScript) {
        var code by remember { mutableStateOf("") }
        var matchField by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showScript = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.ext_add_script), style = T.header, color = colors.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(code, stringResource(R.string.ext_script_hint), { code = it }, lines = 6)
                    Field(matchField, stringResource(R.string.ext_match_hint), { matchField = it })
                }
            },
            confirmButton = {
                val meta = readMeta(code)
                val match = matchField.trim().ifEmpty { meta.second }
                val ready = code.isNotBlank() && match.isNotBlank()
                TextButton(
                    enabled = ready,
                    onClick = {
                        val name = meta.first.ifEmpty { match }
                        Userscripts.add(context, name, match, meta.third, code)
                        showScript = false
                    },
                ) { Text(stringResource(R.string.ext_add), color = if (ready) colors.clay else colors.textMuted) }
            },
            dismissButton = {
                TextButton(onClick = { showScript = false }) { Text(stringResource(R.string.cancel), color = colors.textMuted) }
            },
        )
    }

    if (showPaste) {
        var list by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPaste = false },
            containerColor = colors.surface,
            title = { Text(stringResource(R.string.ext_custom_rules), style = T.header, color = colors.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Field(list, stringResource(R.string.ext_paste_hint), { list = it }, lines = 6)
                    Text(stringResource(R.string.ext_paste_note), style = T.meta, color = colors.textMuted)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = list.isNotBlank(),
                    onClick = {
                        importFrom(list, "")
                        showPaste = false
                    },
                ) { Text(stringResource(R.string.ext_add), color = if (list.isNotBlank()) colors.clay else colors.textMuted) }
            },
            dismissButton = {
                TextButton(onClick = { showPaste = false }) { Text(stringResource(R.string.cancel), color = colors.textMuted) }
            },
        )
    }
}
