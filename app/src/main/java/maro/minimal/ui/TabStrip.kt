package maro.minimal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import maro.minimal.browser.TabLike
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T

/**
 * The wide-screen chrome: a real tab strip across the top, the way a tablet or a foldable
 * is expected to work, instead of the phone's pill and its grid.
 */
@Composable
fun TabStrip(
    tabs: List<TabLike>,
    activeId: String,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onNewTab: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.grid)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { tab ->
            val active = tab.id == activeId
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (active) colors.surface else colors.field)
                    .clickable { onSelect(tab.id) }
                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tab.title.ifBlank { maro.minimal.browser.Urls.display(tab.url) },
                    style = T.cardTitle,
                    color = if (active) colors.text else colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(140.dp),
                )
                Box(
                    modifier = Modifier.size(22.dp).clip(RoundedCornerShape(50)).clickable { onClose(tab.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    CloseGlyph(Modifier.size(8.dp), colors.textMuted)
                }
            }
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(50))
                .background(colors.claySoft)
                .clickable { onNewTab() },
            contentAlignment = Alignment.Center,
        ) {
            PlusGlyph(Modifier.size(12.dp), colors.text)
        }
    }
}
