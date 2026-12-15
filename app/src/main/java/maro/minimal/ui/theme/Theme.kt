package maro.minimal.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The palette is taken from the approved mockups: a warm paper ground, one clay
 * tint, near-black ink. Dark mode is true black, not grey.
 */
data class MinimalColors(
    val isDark: Boolean,
    val page: Color,
    val surface: Color,
    val field: Color,
    val grid: Color,
    val pill: Color,
    val bar: Color,
    val text: Color,
    val textMuted: Color,
    val clay: Color,
    val claySoft: Color,
    val hairline: Color,
)

private val Light = MinimalColors(
    isDark = false,
    page = Color(0xFFFBF9F6),
    surface = Color(0xFFFFFFFF),
    field = Color(0xFFF1EDE7),
    grid = Color(0xFFF3F0EA),
    pill = Color(0xFFFBF9F6),
    bar = Color(0xFFFFFFFF),
    text = Color(0xFF1D1C1A),
    textMuted = Color(0xFF8B837B),
    clay = Color(0xFFA78E7F),
    claySoft = Color(0xFFDED4CD),
    hairline = Color(0xFFE8E2DB),
)

private val Dark = MinimalColors(
    isDark = true,
    page = Color(0xFF000000),
    surface = Color(0xFF0C0C0C),
    field = Color(0xFF141311),
    grid = Color(0xFF000000),
    pill = Color(0xFF0A0A0A),
    bar = Color(0xFF101010),
    text = Color(0xFFF2F0ED),
    textMuted = Color(0xFF8A8681),
    clay = Color(0xFFB49C8C),
    claySoft = Color(0xFF3A3330),
    hairline = Color(0xFF1F1E1C),
)

val LocalMinimalColors = staticCompositionLocalOf { Light }

@Composable
fun MinimalTheme(
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalMinimalColors provides if (dark) Dark else Light) {
        content()
    }
}
