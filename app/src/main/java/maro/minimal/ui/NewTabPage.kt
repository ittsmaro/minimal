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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
import maro.minimal.R
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T
import java.time.LocalDateTime

/** The new tab page: a clock, one field, and the sites he actually opens. Nothing else. */
@Composable
fun NewTabPage(
    onSearch: () -> Unit,
    onOpen: (String) -> Unit,
    frequent: List<Pair<String, String>>,
) {
    val colors = LocalMinimalColors.current
    var now by remember { mutableStateOf(LocalDateTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L * (61L - now.second))
        }
    }

    val clockPattern = stringResource(R.string.clock_pattern)
    val datePattern = stringResource(R.string.date_pattern)

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1.05f))

        Text(text = Fmt.clock(now, clockPattern), style = T.clock, color = colors.text)
        Spacer(Modifier.height(12.dp))
        Text(text = Fmt.date(now, datePattern), style = T.date, color = colors.textMuted)

        Spacer(Modifier.height(48.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 26.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.field)
                .clickable { onSearch() }
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchGlyph(Modifier.size(17.dp), colors.textMuted)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.search_hint), style = T.hint, color = colors.textMuted, maxLines = 1)
        }

        Spacer(Modifier.height(30.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            frequent.forEachIndexed { i, site ->
                if (i > 0) {
                    Box(Modifier.size(3.dp).clip(RoundedCornerShape(50)).background(colors.textMuted.copy(alpha = 0.45f)))
                }
                Text(
                    text = site.first,
                    style = T.link,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { onOpen(site.second) },
                )
            }
        }

        Spacer(Modifier.weight(0.95f))
    }
}
