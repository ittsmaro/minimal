package maro.minimal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import maro.minimal.R
import maro.minimal.ui.theme.LocalMinimalColors
import maro.minimal.ui.theme.T

/**
 * The signature element: one surface that is a pill when collapsed and an address bar
 * when expanded. Geometry, corner radius and fill all come from the same 0..1 value
 * driven by a single spring, so nothing swaps between two bars and no frame jumps.
 */
@Composable
fun BrowserBar(
    expand: Float,
    title: String,
    tabCount: Int,
    blockedCount: Int,
    canGoBack: Boolean,
    address: String,
    addressVisible: Boolean,
    focusRequester: FocusRequester,
    onAddressChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancel: () -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onOpenAddress: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    val interaction = remember { MutableInteractionSource() }

    val inset = lerp(44.dp, 12.dp, expand)
    val cancelSlot = lerp(0.dp, 60.dp, expand)
    val barHeight = lerp(52.dp, 54.dp, expand)
    val radius = lerp(26.dp, 18.dp, expand)
    val fill = lerp(colors.pill, colors.bar, expand)
    val elevation = lerp(8.dp, 14.dp, expand)
    val bottomPad = lerp(20.dp, 10.dp, expand)

    val collapsedAlpha = (1f - expand * 2.4f).coerceIn(0f, 1f)
    val expandedAlpha = ((expand - 0.28f) / 0.72f).coerceIn(0f, 1f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = inset, end = inset, bottom = bottomPad),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(cancelSlot), contentAlignment = Alignment.Center) {
            if (expand > 0.02f) {
                Text(
                    text = stringResource(R.string.cancel),
                    style = T.action,
                    color = colors.text.copy(alpha = expand),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onCancel() }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }

        Surface(
            modifier = Modifier
                .weight(1f)
                .height(barHeight)
                .testTag("pill"),
            shape = RoundedCornerShape(radius),
            color = fill,
            shadowElevation = elevation,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        enabled = expand < 0.5f,
                        indication = null,
                        interactionSource = interaction,
                    ) { onOpenAddress() },
            ) {
                CollapsedContent(
                    alpha = collapsedAlpha,
                    title = title,
                    tabCount = tabCount,
                    blockedCount = blockedCount,
                    canGoBack = canGoBack,
                    onBack = onBack,
                )
                if (addressVisible) {
                    ExpandedContent(
                        alpha = expandedAlpha,
                        active = addressVisible,
                        address = address,
                        focusRequester = focusRequester,
                        onAddressChange = onAddressChange,
                        onSubmit = onSubmit,
                        onClear = onClear,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollapsedContent(
    alpha: Float,
    title: String,
    tabCount: Int,
    blockedCount: Int,
    canGoBack: Boolean,
    onBack: () -> Unit,
) {
    if (alpha <= 0.01f) return
    val colors = LocalMinimalColors.current
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .clickable(enabled = canGoBack) { onBack() },
            contentAlignment = Alignment.Center,
        ) {
            ChevronGlyph(
                modifier = Modifier.size(14.dp),
                color = colors.text.copy(alpha = if (canGoBack) 0.9f else 0.22f),
            )
        }
        Text(
            text = title,
            style = T.pillTitle,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (tabCount > 0) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TabsGlyph(modifier = Modifier.size(11.dp), color = colors.textMuted)
                Text(text = Fmt.number(tabCount), style = T.meta, color = colors.textMuted)
            }
        }
        Box(Modifier.width(1.dp).height(13.dp).background(colors.hairline))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ShieldGlyph(
                modifier = Modifier.size(11.dp),
                color = if (blockedCount > 0) colors.clay else colors.textMuted.copy(alpha = 0.5f),
            )
            Text(text = Fmt.number(blockedCount), style = T.meta, color = colors.textMuted)
        }
    }
}

@Composable
private fun ExpandedContent(
    alpha: Float,
    active: Boolean,
    address: String,
    focusRequester: FocusRequester,
    onAddressChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = LocalMinimalColors.current
    val keyboard = LocalSoftwareKeyboardController.current
    // The field is composed whenever the bar is expanded or still collapsing, so the
    // FocusRequester is attached before anything asks it for focus. Requesting focus on a
    // requester that is not attached throws, which is what closed the app on a pill tap.
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        withFrameNanos { }
        runCatching { focusRequester.requestFocus() }
        runCatching { keyboard?.show() }
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
            .alpha(alpha),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LockGlyph(modifier = Modifier.size(12.dp), color = colors.textMuted)
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = address,
            onValueChange = onAddressChange,
            singleLine = true,
            textStyle = T.body.copy(color = colors.text),
            cursorBrush = SolidColor(colors.clay),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onSubmit() }),
            enabled = active,
            modifier = Modifier
                .weight(1f)
                .testTag("addressField")
                .focusRequester(focusRequester),
            decorationBox = { inner ->
                Box {
                    if (address.isEmpty()) {
                        Text(
                            text = stringResource(R.string.search_hint),
                            style = T.body,
                            color = colors.textMuted,
                            maxLines = 1,
                        )
                    }
                    inner()
                }
            },
        )
        if (address.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable { onClear() },
                contentAlignment = Alignment.Center,
            ) {
                CloseGlyph(modifier = Modifier.size(11.dp), color = colors.textMuted)
            }
        }
    }
}
